package br.com.ghfreitas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.Normalizer

class ContactViewModel(
    private val repository: ContactRepository,
    private val ttsManager: TTSManager
) : ViewModel() {

    private val _allContacts = MutableStateFlow<List<Contact>>(emptyList())
    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())
    val contacts: StateFlow<List<Contact>> = _contacts

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _currentLetterSection = MutableStateFlow("")
    val currentLetterSection: StateFlow<String> = _currentLetterSection

    private val _alphabetSections = MutableStateFlow<List<String>>(emptyList())
    val alphabetSections: StateFlow<List<String>> = _alphabetSections

    private var ttsJob: Job? = null

    fun loadContacts() {
        viewModelScope.launch {
            _isLoading.value = true
            val allContacts = repository.getAllContacts()

            // Sort contacts by normalized name (without accents)
            val sortedContacts = allContacts.sortedBy { contact ->
                normalizeString(contact.name)
            }

            _allContacts.value = sortedContacts
            _contacts.value = sortedContacts

            // Build alphabet sections
            buildAlphabetSections(sortedContacts)

            // Set initial letter section
            if (sortedContacts.isNotEmpty()) {
                _currentLetterSection.value = getLetterSection(sortedContacts[0].name)
            }

            _isLoading.value = false
        }
    }

    private fun buildAlphabetSections(contacts: List<Contact>) {
        val sections = contacts
            .map { getLetterSection(it.name) }
            .distinct()
            .sorted()
        _alphabetSections.value = sections
    }

    private fun normalizeString(text: String): String {
        // Normalize to remove accents (e.g., Á -> A, É -> E)
        return Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
            .uppercase()
    }

    private fun getLetterSection(name: String): String {
        val firstChar = name.firstOrNull() ?: return "#"
        val normalized = normalizeString(firstChar.toString()).firstOrNull() ?: return "#"
        return if (normalized.isLetter()) normalized.toString() else "#"
    }

    fun navigateToNextLetterSection() {
        val sections = _alphabetSections.value
        if (sections.isEmpty()) return

        val currentIndex = sections.indexOf(_currentLetterSection.value)
        // Cycle: if at the end, go to the beginning
        val nextIndex = (currentIndex + 1) % sections.size
        val nextSection = sections[nextIndex]
        _currentLetterSection.value = nextSection
        speakLetterSection(nextSection)
    }

    fun navigateToPreviousLetterSection() {
        val sections = _alphabetSections.value
        if (sections.isEmpty()) return

        val currentIndex = sections.indexOf(_currentLetterSection.value)
        // Cycle: if at the beginning, go to the end
        val previousIndex = if (currentIndex <= 0) sections.size - 1 else currentIndex - 1
        val previousSection = sections[previousIndex]
        _currentLetterSection.value = previousSection
        speakLetterSection(previousSection)
    }

    fun updateCurrentLetterFromContact(contactName: String) {
        _currentLetterSection.value = getLetterSection(contactName)
    }

    private fun speakLetterSection(letter: String) {
        ttsJob?.cancel()
        ttsManager.stop()
        ttsJob = viewModelScope.launch {
            delay(200)
            ttsManager.speak("Letra $letter")
        }
    }


    fun speakContactName(name: String) {
        // Cancel any pending TTS
        ttsJob?.cancel()
        ttsManager.stop()

        // Launch new TTS with 500ms debounce
        ttsJob = viewModelScope.launch {
            delay(500)
            ttsManager.speak(name)
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsJob?.cancel()
        ttsManager.stop()
    }
}
