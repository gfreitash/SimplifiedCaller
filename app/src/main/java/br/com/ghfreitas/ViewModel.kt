package br.com.ghfreitas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class ContactViewModel(
    private val repository: ContactRepository,
    private val ttsManager: TTSManager
) : ViewModel() {

    private val _allContacts = MutableStateFlow<List<Contact>>(emptyList())
    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())
    val contacts: StateFlow<List<Contact>> = _contacts

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading

    private var ttsJob: Job? = null

    fun loadContacts() {
        viewModelScope.launch {
            _isLoading.value = true
            val allContacts = repository.getAllContacts()
            _allContacts.value = allContacts
            _contacts.value = allContacts
            _isLoading.value = false
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        _contacts.value = if (query.isBlank()) {
            _allContacts.value
        } else {
            _allContacts.value.filter { contact ->
                contact.name.contains(query, ignoreCase = true) ||
                contact.phoneNumber.contains(query)
            }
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
