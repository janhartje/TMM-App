package io.github.lycheeappf.tmm.config

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Sichert beabsichtigte Schutzmaßnahmen in Manifest und XML-Konfiguration ab.
 * Reine JVM-Tests auf den Quelldateien; Arbeitsverzeichnis ist das Modul `app/`.
 */
class ManifestHardeningTest {

    private val ns = "http://schemas.android.com/apk/res/android"

    private fun parse(path: String): Element =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(File(path)).documentElement

    private fun Element.children(tag: String): List<Element> =
        (0 until childNodes.length).map { childNodes.item(it) }
            .filter { it.nodeType == Node.ELEMENT_NODE && it.nodeName == tag }
            .map { it as Element }

    private val manifest get() = parse("src/main/AndroidManifest.xml")
    private val application get() = manifest.children("application").single()

    @Test fun `Telefonie-Hardware ist als optional deklariert`() {
        val telephony = manifest.children("uses-feature").singleOrNull {
            it.getAttributeNS(ns, "name") == "android.hardware.telephony"
        }
        assertThat(telephony).isNotNull()
        assertThat(telephony!!.getAttributeNS(ns, "required")).isEqualTo("false")
    }

    @Test fun `Backup ist abgeschaltet`() {
        assertThat(application.getAttributeNS(ns, "allowBackup")).isEqualTo("false")
        assertThat(application.getAttributeNS(ns, "fullBackupContent")).isEqualTo("false")
    }

    @Test fun `Cloud-Backup und Geraetetransfer schliessen alle Datendomaenen aus`() {
        val rules = parse("src/main/res/xml/data_extraction_rules.xml")
        val required = setOf("root", "file", "database", "sharedpref", "external")
        for (section in listOf("cloud-backup", "device-transfer")) {
            val excluded = rules.children(section).single().children("exclude")
                .map { it.getAttribute("domain") }.toSet()
            assertThat(excluded).containsAtLeastElementsIn(required)
            assertThat(rules.children(section).single().children("include")).isEmpty()
        }
    }

    @Test fun `FileProvider ist nicht exportiert und auf das Diagnose-Unterverzeichnis begrenzt`() {
        val provider = application.children("provider").single {
            it.getAttributeNS(ns, "name") == "androidx.core.content.FileProvider"
        }
        assertThat(provider.getAttributeNS(ns, "exported")).isEqualTo("false")

        val paths = parse("src/main/res/xml/file_paths.xml")
        val entries = (0 until paths.childNodes.length).map { paths.childNodes.item(it) }
            .filter { it.nodeType == Node.ELEMENT_NODE }.map { it as Element }
        assertThat(entries).hasSize(1)
        assertThat(entries.single().nodeName).isEqualTo("cache-path")
        assertThat(entries.single().getAttribute("path")).isEqualTo("diagnostics/")
    }

    @Test fun `Cleartext-Verkehr ist abgeschaltet`() {
        val config = parse("src/main/res/xml/network_security_config.xml")
        assertThat(config.children("base-config").single().getAttribute("cleartextTrafficPermitted"))
            .isEqualTo("false")
        assertThat(config.children("domain-config")).isEmpty()
    }

    @Test fun `Exportierte Komponenten entsprechen der geprueften Liste`() {
        val exported = buildSet {
            for (kind in listOf("activity", "service", "receiver", "provider")) {
                application.children(kind)
                    .filter { it.getAttributeNS(ns, "exported") == "true" }
                    .forEach { add(it.getAttributeNS(ns, "name")) }
            }
        }
        assertThat(exported).containsExactly(
            ".MainActivity",
            ".sms.default_app.ShellSendActivity",
            ".sms.default_app.DeliverSmsReceiver",
            ".sms.default_app.DeliverMmsReceiver",
            ".sms.default_app.HeadlessSmsSendService",
            ".listener.NotificationForwardingService",
            ".platform.BootReceiver"
        )
    }

    @Test fun `Systemgebundene Komponenten verlangen die Systemberechtigung`() {
        val required = mapOf(
            ".sms.default_app.DeliverSmsReceiver" to "android.permission.BROADCAST_SMS",
            ".sms.default_app.DeliverMmsReceiver" to "android.permission.BROADCAST_WAP_PUSH",
            ".sms.default_app.HeadlessSmsSendService" to "android.permission.SEND_RESPOND_VIA_MESSAGE",
            ".listener.NotificationForwardingService" to "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"
        )
        val all = listOf("service", "receiver").flatMap { application.children(it) }
        for ((name, permission) in required) {
            val component = all.single { it.getAttributeNS(ns, "name") == name }
            assertThat(component.getAttributeNS(ns, "permission")).isEqualTo(permission)
        }
    }

    @Test fun `Deklarierte Berechtigungen entsprechen dem geprueften Bestand`() {
        val declared = manifest.children("uses-permission")
            .map { it.getAttributeNS(ns, "name").removePrefix("android.permission.") }
        assertThat(declared).containsNoDuplicates()
        assertThat(declared).containsExactly(
            "RECEIVE_SMS", "READ_SMS", "SEND_SMS", "READ_PHONE_STATE", "READ_PHONE_NUMBERS",
            "RECEIVE_MMS", "RECEIVE_WAP_PUSH", "BIND_NOTIFICATION_LISTENER_SERVICE",
            "POST_NOTIFICATIONS", "WAKE_LOCK", "RECEIVE_BOOT_COMPLETED", "WRITE_CONTACTS",
            "READ_CONTACTS", "INTERNET", "ACCESS_NETWORK_STATE", "BLUETOOTH_CONNECT",
            "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION"
        )
    }
}
