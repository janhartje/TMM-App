package io.github.lycheeappf.tmm.channel.notification

import android.content.ClipDescription
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class FallbackClipboardTest {

    @Test fun `kopierter Reply-Text ist als sensibel markiert`() {
        val clip = FallbackNotifier.buildClip("synthetischer Antworttext")

        assertThat(clip.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE)).isTrue()
        assertThat(clip.getItemAt(0).text.toString()).isEqualTo("synthetischer Antworttext")
    }
}
