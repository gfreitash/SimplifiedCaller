package br.com.ghfreitas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.ghfreitas.data.FavoritesRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.Normalizer

data class ContactWithFavorite(
    val contact: Contact,
    val isFavorite: Boolean
)

class ContactViewModel(
    private val repository: ContactRepository,
    private val favoritesRepository: FavoritesRepository,
    private val ttsManager: TTSManager
) : ViewModel() {

    private val _allContacts = MutableStateFlow<List<Contact>>(emptyList())
    private val _contacts = MutableStateFlow<List<ContactWithFavorite>>(emptyList())
    val contacts: StateFlow<List<ContactWithFavorite>> = _contacts

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _currentLetterSection = MutableStateFlow("")
    val currentLetterSection: StateFlow<String> = _currentLetterSection

    private val _alphabetSections = MutableStateFlow<List<String>>(emptyList())
    val alphabetSections: StateFlow<List<String>> = _alphabetSections

    private val _isInFavoritesCategory = MutableStateFlow(true)
    val isInFavoritesCategory: StateFlow<Boolean> = _isInFavoritesCategory

    // Map from letter section to first contact index in that section
    private val _sectionToIndexMap = MutableStateFlow<Map<String, Int>>(emptyMap())
    val sectionToIndexMap: StateFlow<Map<String, Int>> = _sectionToIndexMap

    private var favoriteCount = 0

    private var ttsJob: Job? = null
    private var loadContactsJob: Job? = null
    private var isContactsLoaded = false

    companion object {
        const val FAVORITES_SECTION = "★"
    }

    fun loadContacts() {
        // Prevent multiple simultaneous loads
        if (loadContactsJob?.isActive == true || isContactsLoaded) {
            return
        }

        loadContactsJob = viewModelScope.launch {
            _isLoading.value = true
            val allContacts = repository.getAllContacts()

            // Sort contacts by normalized name (without accents)
            val sortedContacts = allContacts.sortedBy { contact ->
                normalizeString(contact.name)
            }

            _allContacts.value = sortedContacts

            // Combine contacts with favorites info
            favoritesRepository.getAllFavorites().collect { favoritesList ->
                val favoriteIds = favoritesList.map { it.contactId }.toSet()
                val contactsWithFavorites = sortedContacts.map { contact ->
                    ContactWithFavorite(
                        contact = contact,
                        isFavorite = favoriteIds.contains(contact.id)
                    )
                }

                // Separate favorites from the sorted list
                val favorites = contactsWithFavorites.filter { it.isFavorite }

                // Build final list: favorites at the beginning, then ALL contacts alphabetically
                // Favorites will appear twice: once at the start (indices 0 to favoriteCount-1),
                // and again in their alphabetical position
                val finalList = favorites + contactsWithFavorites

                favoriteCount = favorites.size
                _contacts.value = finalList

                android.util.Log.d("ContactViewModel", """
                    ===== Contacts Loaded =====
                    Total Contacts: ${finalList.size}
                    Favorites Count: $favoriteCount
                    Favorites: ${favorites.map { "${it.contact.name} (${it.contact.id})" }}
                    First 10 contacts in list:
                    ${finalList.take(10).mapIndexed { idx, c -> "  [$idx] ${c.contact.name} (fav=${c.isFavorite})" }.joinToString("\n")}
                    ===========================
                """.trimIndent())

                // Build alphabet sections (include favorites section if there are any)
                buildAlphabetSections(finalList)

                // Set initial letter section to favorites if we have any
                if (finalList.isNotEmpty()) {
                    if (favoriteCount > 0) {
                        _currentLetterSection.value = FAVORITES_SECTION
                        _isInFavoritesCategory.value = true
                    } else {
                        _currentLetterSection.value = getLetterSection(finalList.first().contact.name)
                        _isInFavoritesCategory.value = false
                    }
                }

                _isLoading.value = false
                isContactsLoaded = true
            }
        }
    }

    suspend fun toggleFavorite(contactId: String) {
        favoritesRepository.toggleFavorite(contactId)
    }

    private fun buildAlphabetSections(contacts: List<ContactWithFavorite>) {
        val hasFavorites = contacts.any { it.isFavorite }

        // Get all letter sections from contact names (not from favorites status)
        val letterSections = contacts
            .map { contact -> getLetterSection(contact.contact.name) }
            .distinct()
            .sorted()

        // Ensure favorites section is always first if it exists
        _alphabetSections.value = if (hasFavorites) {
            listOf(FAVORITES_SECTION) + letterSections
        } else {
            letterSections
        }

        // Build map from section to first index
        buildSectionToIndexMap(contacts, hasFavorites)
    }

    private fun buildSectionToIndexMap(contacts: List<ContactWithFavorite>, hasFavorites: Boolean) {
        val map = mutableMapOf<String, Int>()

        // Add favorites section if it exists (always starts at index 0)
        if (hasFavorites && favoriteCount > 0) {
            map[FAVORITES_SECTION] = 0
        }

        // Track seen sections to only record the FIRST occurrence
        val seenSections = mutableSetOf<String>()

        contacts.forEachIndexed { index, contactWithFavorite ->
            // Skip the favorites section at the beginning (indices 0 to favoriteCount-1)
            // We want to map letter sections to their alphabetical positions, not favorites
            if (index < favoriteCount) {
                return@forEachIndexed
            }

            val section = getLetterSection(contactWithFavorite.contact.name)

            // Only record the first index for each section
            if (section !in seenSections) {
                map[section] = index
                seenSections.add(section)
            }
        }

        _sectionToIndexMap.value = map

        android.util.Log.d("ContactViewModel", """
            ===== Section to Index Map =====
            ${map.entries.sortedBy { it.key }.joinToString("\n") { "  ${it.key} -> ${it.value}" }}
            ================================
        """.trimIndent())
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

    fun navigateToNextLetterSection(onNavigate: (Int) -> Unit) {
        val sections = _alphabetSections.value
        if (sections.isEmpty()) return

        val currentIndex = sections.indexOf(_currentLetterSection.value)
        // Cycle: if at the end, go to the beginning
        val nextIndex = (currentIndex + 1) % sections.size
        val nextSection = sections[nextIndex]

        android.util.Log.d("ContactViewModel", "BUTTON: Next letter ${_currentLetterSection.value} -> $nextSection")

        _currentLetterSection.value = nextSection

        // Update category state
        val newCategoryState = (nextSection == FAVORITES_SECTION)
        android.util.Log.d("ContactViewModel", "BUTTON: Setting isInFavoritesCategory = $newCategoryState")
        _isInFavoritesCategory.value = newCategoryState

        // Navigate to the first contact in this section
        // For favorites section, always go to index 0
        // For letter sections, use the map (which skips favorites)
        val targetIndex = if (nextSection == FAVORITES_SECTION) {
            0
        } else {
            _sectionToIndexMap.value[nextSection]
        }

        targetIndex?.let { index ->
            android.util.Log.d("ContactViewModel", "BUTTON: Navigating to index $index for section $nextSection")
            onNavigate(index)
        }

        speakLetterSection(nextSection)
    }

    fun navigateToPreviousLetterSection(onNavigate: (Int) -> Unit) {
        val sections = _alphabetSections.value
        if (sections.isEmpty()) return

        val currentIndex = sections.indexOf(_currentLetterSection.value)
        // Cycle: if at the beginning, go to the end
        val previousIndex = if (currentIndex <= 0) sections.size - 1 else currentIndex - 1
        val previousSection = sections[previousIndex]

        android.util.Log.d("ContactViewModel", "BUTTON: Previous letter ${_currentLetterSection.value} -> $previousSection")

        _currentLetterSection.value = previousSection

        // Update category state
        val newCategoryState = (previousSection == FAVORITES_SECTION)
        android.util.Log.d("ContactViewModel", "BUTTON: Setting isInFavoritesCategory = $newCategoryState")
        _isInFavoritesCategory.value = newCategoryState

        // Navigate to the first contact in this section
        // For favorites section, always go to index 0
        // For letter sections, use the map (which skips favorites)
        val targetIndex = if (previousSection == FAVORITES_SECTION) {
            0
        } else {
            _sectionToIndexMap.value[previousSection]
        }

        targetIndex?.let { index ->
            android.util.Log.d("ContactViewModel", "BUTTON: Navigating to index $index for section $previousSection")
            onNavigate(index)
        }

        speakLetterSection(previousSection)
    }

    fun updateCurrentLetterFromContact(contactIndex: Int) {
        val isInFavorites = _isInFavoritesCategory.value
        val contact = _contacts.value.getOrNull(contactIndex)

        android.util.Log.d("ContactViewModel", """
            ===== updateCurrentLetterFromContact =====
            Current Index: $contactIndex
            Favorite Range: 0-${favoriteCount - 1} (count: $favoriteCount)
            Is In Favorites Category: $isInFavorites
            Contact Name: ${contact?.contact?.name}
            Contact Is Favorite: ${contact?.isFavorite}
            Current Letter Section: ${_currentLetterSection.value}
            ==========================================
        """.trimIndent())

        // State transitions:
        // - Entering favorites: index becomes 0->(favoriteCount-1)
        // - Exiting favorites: index becomes favoriteCount (first non-favorite)

        if (isInFavorites) {
            // Currently in favorites category
            if (contactIndex >= favoriteCount) {
                // Crossed the boundary - exit favorites category
                android.util.Log.d("ContactViewModel", "TRANSITION: Exiting favorites category")
                _isInFavoritesCategory.value = false
                contact?.let {
                    val newSection = getLetterSection(it.contact.name)
                    android.util.Log.d("ContactViewModel", "Setting letter section to: $newSection")
                    _currentLetterSection.value = newSection
                }
            } else {
                android.util.Log.d("ContactViewModel", "Staying in favorites category (index $contactIndex < $favoriteCount)")
            }
        } else {
            // Currently NOT in favorites category
            if (contactIndex < favoriteCount) {
                // We're viewing a favorite contact, but we're NOT in favorites category
                // This means we're viewing it in its letter section (e.g., "Adriana" in section "A")
                // DO NOT enter favorites category - stay in the current letter section
                contact?.let {
                    val contactLetterSection = getLetterSection(it.contact.name)
                    if (contactLetterSection != _currentLetterSection.value) {
                        android.util.Log.d("ContactViewModel", "Favorite in different letter section: ${_currentLetterSection.value} -> $contactLetterSection")
                        _currentLetterSection.value = contactLetterSection
                    } else {
                        android.util.Log.d("ContactViewModel", "Viewing favorite in its letter section: $contactLetterSection")
                    }
                }
            } else {
                // Normal letter section update
                contact?.let {
                    val newLetterSection = getLetterSection(it.contact.name)
                    if (newLetterSection != _currentLetterSection.value) {
                        android.util.Log.d("ContactViewModel", "Letter section change: ${_currentLetterSection.value} -> $newLetterSection")
                        _currentLetterSection.value = newLetterSection
                    } else {
                        android.util.Log.d("ContactViewModel", "Staying in letter section: $newLetterSection")
                    }
                }
            }
        }
    }

    private fun speakLetterSection(letter: String) {
        ttsJob?.cancel()
        ttsManager.stop()
        ttsJob = viewModelScope.launch {
            delay(200)
            val announcement = if (letter == FAVORITES_SECTION) "Favoritos" else "Letra $letter"
            ttsManager.speak(announcement)
        }
    }


    fun speakContactName(name: String, isFavorite: Boolean = false) {
        // Cancel any pending TTS
        ttsJob?.cancel()
        ttsManager.stop()

        // Launch new TTS with 500ms debounce
        ttsJob = viewModelScope.launch {
            delay(500)
            val announcement = if (isFavorite) "Favorito: $name" else name
            ttsManager.speak(announcement)
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsJob?.cancel()
        ttsManager.stop()
    }
}
