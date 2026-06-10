package com.example

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ThumbnailState(
    val backgroundType: Int = 0, // 0 to 4
    val templateId: Int = 0,
    val overlayText: String = "EPIC WIN"
)

data class AppState(
    val keyword: String = "",
    val isGenerating: Boolean = false,
    val thumbnail: ThumbnailState = ThumbnailState(),
    val titles: List<String> = emptyList(),
    val description: String = ""
)

class AppViewModel : ViewModel() {
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    private val apiKey = BuildConfig.GEMINI_API_KEY

    fun updateKeyword(keyword: String) {
        _state.update { it.copy(keyword = keyword) }
    }

    fun generateChaos() {
        val currentKeyword = _state.value.keyword.takeIf { it.isNotBlank() } ?: "Random Viral Trend"
        
        _state.update { it.copy(isGenerating = true) }
        
        // Randomize Thumbnail locally
        val words = currentKeyword.split(" ")
        val shortKeyword = words.take(2).joinToString(" ")
        val randomWords = listOf("WOW!", "SECRET EXPOSED", "NEVER DO THIS", "TRUTH!", "FINALLY", "OMG")
        val randomText = if (shortKeyword.length < 10 && shortKeyword.isNotBlank()) shortKeyword.uppercase() else randomWords.random()
        
        _state.update {
            it.copy(
                thumbnail = ThumbnailState(
                    backgroundType = (0..4).random(),
                    templateId = (0..4).random(),
                    overlayText = randomText
                )
            )
        }

        // Call Gemini for Titles and Description
        viewModelScope.launch {
            try {
                val titlesResult = generateTitles(currentKeyword)
                val descriptionResult = generateDescription(currentKeyword, titlesResult.firstOrNull() ?: currentKeyword)
                
                _state.update {
                    it.copy(
                        isGenerating = false,
                        titles = titlesResult.filter { it.isNotBlank() }.take(5),
                        description = descriptionResult
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isGenerating = false,
                        titles = listOf("Error generating titles", e.message ?: "Unknown error"),
                        description = "Failed to generate description. Please check your API key."
                    )
                }
            }
        }
    }

    private suspend fun generateTitles(keyword: String): List<String> = withContext(Dispatchers.IO) {
        if (apiKey.isEmpty() || apiKey.contains("MY_GEMINI_API_KEY")) {
            return@withContext listOf(
                "I tried $keyword for 30 days... Never again.",
                "5 Mistakes Every Beginner Makes with $keyword",
                "Is $keyword Actually Worth It?",
                "How to $keyword for Beginners (Step-by-Step)",
                "THE SHOCKING TRUTH ABOUT $keyword!"
            )
        }

        val prompt = "Generate exactly 5 viral YouTube titles for the niche/topic: '$keyword'. " +
            "Provide them as a plain text list, one per line, no numbering. " +
            "Include these types: 1. Clickbait/Curiosity Gap, 2. Authority/Listicle, 3. Question/Hype, 4. SEO Optimized, 5. High-energy Wildcard."
        
        val request = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt))))
        )
        val response = RetrofitClient.service.generateContent(apiKey, request)
        val text = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: ""
        return@withContext text.lines().map { it.trim().removePrefix("- ").removePrefix("* ") }.filter { it.isNotEmpty() }
    }

    private suspend fun generateDescription(keyword: String, mainTitle: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isEmpty() || apiKey.contains("MY_GEMINI_API_KEY")) {
            return@withContext "Are you looking into $mainTitle but don't know where to start? In this video, we break down $keyword so you don't make the standard beginner mistakes.\n\n" +
                    "⏳ Timestamps:\n0:00 - The Hook\n1:20 - What no one tells you\n\n" +
                    "🔗 Links & Socials:\nTwitter: @creator\n\n#$keyword #youtube #viral"
        }

        val prompt = "Write a high-ranking YouTube video description for the title: '$mainTitle' and topic: '$keyword'. " +
            "Include exactly these 3 parts: 1. Hook (First 2 lines incorporating keywords), " +
            "2. Timestamps/Outline Placeholder, 3. Metadata & Socials (random hashtags and placeholders for links)."
            
        val request = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = prompt))))
        )
        val response = RetrofitClient.service.generateContent(apiKey, request)
        return@withContext response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: ""
    }
}
