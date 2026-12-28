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
GRADLE_SHA256 = "f397b287023acdba1e9f6fc5ea72d22dd63669d59ed4a289a29b1a76eee151c6"
GRADLE_URL = "https\\://services.gradle.org/distributions/gradle-8.11.1-bin.zip"
VERSIONS = ROOT / "gradle" / "libs.versions.toml"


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
        self.assertRegex(t, r"branches:\s*\[\s*main\s*,\s*audit/actions-delivery\s*,\s*ci/android-lint\s*\]")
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
        self.assertIn("build-tools;35.0.0", t)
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


class LintTest(unittest.TestCase):
    def test_lint_schritt_laeuft_vor_apk_bau_und_upload(self):
        t = text()
        self.assertIn(":app:lintDebug", t)
        self.assertLess(t.index(":app:lintDebug"), t.index(":app:assembleDebug"))
        self.assertLess(t.index(":app:lintDebug"), t.index("actions/upload-artifact"))

    def test_lint_ist_nicht_aufweichbar(self):
        t = text()
        self.assertNotIn("continue-on-error", t)
        self.assertNotRegex(t, r"lintDebug[^\n]*(\|\||;\s*true)")
        self.assertNotRegex(t, r"(?i)-x\s+lint")

    def test_build_tools_der_signaturpruefung_passen_zur_installation(self):
        t = text()
        self.assertIn("build-tools/35.0.0/apksigner", t)
        self.assertNotIn("34.0.0", t)


class SechzehnKbTest(unittest.TestCase):
    def test_zipalign_prueft_exakt_die_dist_apk_mit_16_kb_seitenausrichtung(self):
        self.assertIn(
            '"$ANDROID_HOME/build-tools/35.0.0/zipalign" -c -P 16 4 dist/app-debug.apk',
            text(),
        )

    def test_zipalign_laeuft_nach_dem_bau_und_vor_dem_upload(self):
        t = text()
        i_check = t.index("zipalign")
        self.assertLess(t.index("cp app/build/outputs/apk/debug/app-debug.apk dist/"), i_check)
        self.assertLess(i_check, t.index("actions/upload-artifact"))

    def test_zipalign_fehler_stoppt_den_upload(self):
        t = text()
        self.assertNotIn("continue-on-error", t)
        blocks = re.split(r"(?m)^      - ", t)
        check, = [block for block in blocks if "/zipalign" in block]
        self.assertEqual(check.strip().splitlines(), [
            "name: 16-KB-ZIP-Ausrichtung prüfen",
            "        run: |",
            "          set -euo pipefail",
            '          "$ANDROID_HOME/build-tools/35.0.0/zipalign" -c -P 16 4 dist/app-debug.apk',
        ])
        upload, = [block for block in blocks if "uses: actions/upload-artifact@" in block]
        self.assertNotRegex(upload, r"(?m)^[ \t]*if[ \t]*:")


class WrapperTest(unittest.TestCase):
    def test_distribution_hash_gesetzt(self):
        self.assertIn(
            f"distributionSha256Sum={GRADLE_SHA256}",
            WRAPPER.read_text(encoding="utf-8").splitlines(),
        )

    def test_distribution_url_passt_zum_hash(self):
        self.assertIn(
            f"distributionUrl={GRADLE_URL}",
            WRAPPER.read_text(encoding="utf-8").splitlines(),
        )

    def test_agp_ist_mit_gradle_8_11_1_und_api_36_vereinbar(self):
        self.assertRegex(VERSIONS.read_text(encoding="utf-8"), r'(?m)^agp = "8\.10\.1"$')


if __name__ == "__main__":
    unittest.main()
