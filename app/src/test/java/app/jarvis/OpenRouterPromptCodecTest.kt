package app.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OpenRouterPromptCodecTest {
    @Test
    fun parsesSystemUserAndAssistantMessagesInOrder() {
        val messages = OpenRouterPromptCodec.parsePrompt(
            "<|im_start|>system\nFollow the rules.<|im_end|>\n" +
                "<|im_start|>user\nHelp me debug this.<|im_end|>\n" +
                "<|im_start|>assistant\nWhat error do you see?<|im_end|>\n" +
                "<|im_start|>user\nThe app crashes.<|im_end|>"
        )

        assertEquals(
            listOf("system", "user", "assistant", "user"),
            messages.map { it.role }
        )
        assertEquals("The app crashes.", OpenRouterPromptCodec.lastUserText(messages))
    }

    @Test
    fun treatsUnstructuredPromptAsOneUserMessage() {
        val messages = OpenRouterPromptCodec.parsePrompt("A plain prompt")

        assertEquals(1, messages.size)
        assertEquals("user", messages.single().role)
        assertEquals("A plain prompt", messages.single().content)
    }

    @Test
    fun imageInputIsRestrictedToVision() {
        assertThrows(IllegalArgumentException::class.java) {
            OpenRouterPromptCodec.validateImageInput(
                profileId = "friday",
                imageBase64 = "aGVsbG8=",
                imageMimeType = "image/jpeg"
            )
        }
    }

    @Test
    fun visionAcceptsOnlySupportedNonEmptyImageData() {
        OpenRouterPromptCodec.validateImageInput("vision", "aGVsbG8=", "image/jpeg")
        OpenRouterPromptCodec.validateImageInput("VISION", "aGVsbG8=", "image/webp")

        assertThrows(IllegalArgumentException::class.java) {
            OpenRouterPromptCodec.validateImageInput("vision", "", "image/jpeg")
        }
        assertThrows(IllegalArgumentException::class.java) {
            OpenRouterPromptCodec.validateImageInput("vision", "aGVsbG8=", "image/gif")
        }
    }

    @Test
    fun returnsHelpfulImagePromptWhenNoUserMessageExists() {
        assertEquals(
            "Please analyse the supplied image.",
            OpenRouterPromptCodec.lastUserText(
                listOf(OpenRouterPromptCodec.Message("system", "System rules"))
            )
        )
    }
}
