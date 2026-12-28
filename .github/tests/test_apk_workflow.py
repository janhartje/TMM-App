"""Statische Prüfung des APK-Workflows und des Gradle-Wrappers (nur Standardbibliothek)."""
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
WORKFLOW = ROOT / ".github" / "workflows" / "build-apk.yml"
WRAPPER = ROOT / "gradle" / "wrapper" / "gradle-wrapper.properties"

PINS = {
    "actions/checkout": "11d5960a326750d5838078e36cf38b85af677262",
    "actions/setup-java": "cf277c60eb25467037889841efdb72551f06f6c3",
    "actions/upload-artifact": "ea165f8d65b6e75b540449e92b4886f43607fa02",
}
GRADLE_SHA256 = "31c55713e40233a8303827ceb42ca48a47267a0ad4bab9177123121e71524c26"


def text() -> str:
    return WORKFLOW.read_text(encoding="utf-8")


class WorkflowTest(unittest.TestCase):
    def test_uses_ausschliesslich_gepinnte_commits(self):
        uses = re.findall(r"^\s*-?\s*uses:\s*(\S+)", text(), re.M)
        self.assertEqual(sorted(u.split("@")[0] for u in uses), sorted(PINS))
        for ref in uses:
            name, sha = ref.split("@")
            self.assertEqual(sha, PINS[name], name)

    def test_trigger_push_main_und_lieferbranch_sowie_dispatch(self):
        t = text()
        self.assertRegex(t, r"branches:\s*\[\s*main\s*,\s*audit/actions-delivery\s*\]")
        self.assertIn("workflow_dispatch:", t)
        self.assertNotIn("pull_request_target", t)

    def test_minimale_rechte_und_kein_persistiertes_token(self):
        t = text()
        self.assertRegex(t, r"(?m)^permissions:\s*\n\s+contents:\s*read\s*$")
        self.assertRegex(t, r"persist-credentials:\s*false")
        self.assertNotIn("secrets.", t)
        self.assertNotIn("self-hosted", t)
        self.assertRegex(t, r"runs-on:\s*ubuntu-latest")

    def test_toolchain_und_bauschritte(self):
        t = text()
        self.assertRegex(t, r"distribution:\s*temurin")
        self.assertRegex(t, r"java-version:\s*['\"]?17")
        self.assertIn("platforms;android-36", t)
        self.assertIn("build-tools;34.0.0", t)
        self.assertIn("bash ./gradlew", t)
        self.assertNotRegex(t, r"(?m)^\s*run:\s*\./gradlew")

    def test_tests_laufen_vor_dem_apk_bau_und_upload(self):
        t = text()
        i_test = t.index(":app:testDebugUnitTest")
        i_build = t.index(":app:assembleDebug")
        i_sign = re.search(r'apksigner"?\s+verify', t).start()
        i_sum = t.index("sha256sum")
        i_up = t.index("actions/upload-artifact")
        self.assertLess(i_test, i_build)
        self.assertLess(i_build, i_sign)
        self.assertLess(i_sign, i_up)
        self.assertLess(i_sum, i_up)

    def test_artefakt_enthaelt_apk_und_pruefsummen_mit_haltbarkeit(self):
        t = text()
        self.assertIn("SHA256SUMS", t)
        self.assertIn("app-debug.apk", t)
        self.assertRegex(t, r"retention-days:\s*\d+")
        self.assertRegex(t, r"if-no-files-found:\s*error")

    def test_kein_release_und_kein_deployment(self):
        t = text().lower()
        for verboten in ("gh release", "action-gh-release", "create-release", "deploy"):
            self.assertNotIn(verboten, t)


class WrapperTest(unittest.TestCase):
    def test_distribution_hash_gesetzt(self):
        self.assertIn(
            f"distributionSha256Sum={GRADLE_SHA256}",
            WRAPPER.read_text(encoding="utf-8").splitlines(),
        )


if __name__ == "__main__":
    unittest.main()
