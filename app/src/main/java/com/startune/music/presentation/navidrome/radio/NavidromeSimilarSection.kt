package com.startune.music.presentation.navidrome.radio

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.startune.music.R
import com.startune.music.data.model.Song
import com.startune.music.data.navidrome.NavidromeAccounts
import com.startune.music.data.navidrome.NavidromeSimilarArtist
import com.startune.music.data.navidrome.NavidromeSongRef
import com.startune.music.data.navidrome.NavidromeSongUri
import com.startune.music.presentation.components.SmartImage
import com.startune.music.ui.theme.RoundedSans
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Similar artists and radio for one Navidrome artist, from the server of
 * the account its songs belong to. Hidden entirely for local artists, so
 * the artist screen only changes where a server can answer.
 */
@HiltViewModel
class NavidromeSimilarViewModel @Inject constructor(
    private val accounts: NavidromeAccounts,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _similarArtists =
        MutableStateFlow<ImmutableList<NavidromeSimilarArtist>>(persistentListOf())
    val similarArtists: StateFlow<ImmutableList<NavidromeSimilarArtist>> =
        _similarArtists.asStateFlow()

    private val _isRadioLoading = MutableStateFlow(false)
    val isRadioLoading: StateFlow<Boolean> = _isRadioLoading.asStateFlow()

    private var loadedSeedKey: String? = null

    /** Loads similar artists for [seedSong]; a no-op for non-Navidrome songs. */
    fun load(seedSong: Song?) {
        val serverSongId = seedSong?.navidromeId ?: return
        val key = "${seedSong.contentUriString}|$serverSongId"
        if (loadedSeedKey == key) return
        loadedSeedKey = key
        _similarArtists.value = persistentListOf()
        viewModelScope.launch {
            val repository = repositoryFor(seedSong, serverSongId) ?: return@launch
            repository.similarArtists(serverSongId)
                .onSuccess { _similarArtists.value = it.toImmutableList() }
        }
    }

    /**
     * Starts radio from [seedSong]: the seed first, then the server's
     * similar songs, handed to [play] as one queue.
     */
    fun startRadio(seedSong: Song, play: (List<Song>) -> Unit) {
        val serverSongId = seedSong.navidromeId ?: return
        if (_isRadioLoading.value) return
        _isRadioLoading.value = true
        viewModelScope.launch {
            val repository = repositoryFor(seedSong, serverSongId)
            val radio = repository?.radioSongs(serverSongId)?.getOrNull().orEmpty()
            _isRadioLoading.value = false
            if (radio.isEmpty()) {
                Toast.makeText(
                    context,
                    context.getString(R.string.navidrome_radio_empty),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                play(listOf(seedSong) + radio)
            }
        }
    }

    private fun repositoryFor(seedSong: Song, serverSongId: String) =
        accounts.forSong(
            NavidromeSongUri.parse(seedSong.contentUriString)
                ?: NavidromeSongRef(null, serverSongId)
        )
}

/**
 * Similar artists row plus a radio button, for the artist screen. Renders
 * nothing when [seedSong] is not a Navidrome song or the server has no
 * similar artists in this account, apart from the radio button, which
 * still works from top and random songs.
 */
@Composable
fun NavidromeSimilarSection(
    seedSong: Song?,
    artistName: String,
    onArtistClick: (Long) -> Unit,
    onPlayRadio: (List<Song>, String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NavidromeSimilarViewModel = hiltViewModel()
) {
    if (seedSong?.navidromeId == null) return
    val similarArtists by viewModel.similarArtists.collectAsStateWithLifecycle()
    val isRadioLoading by viewModel.isRadioLoading.collectAsStateWithLifecycle()
    val resources = LocalResources.current

    LaunchedEffect(seedSong.contentUriString, seedSong.navidromeId) {
        viewModel.load(seedSong)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (similarArtists.isNotEmpty()) {
            Text(
                text = stringResource(R.string.navidrome_similar_artists_title),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = RoundedSans,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                items(
                    items = similarArtists,
                    key = { "similar_${it.artistId}" }
                ) { artist ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(84.dp)
                            .clickable { onArtistClick(artist.artistId) }
                    ) {
                        SmartImage(
                            model = artist.coverUri,
                            contentDescription = artist.name,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = RoundedSans,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        FilledTonalButton(
            onClick = {
                viewModel.startRadio(seedSong) { queue ->
                    onPlayRadio(
                        queue,
                        resources.getString(
                            R.string.navidrome_radio_queue_name,
                            artistName
                        )
                    )
                }
            },
            enabled = !isRadioLoading,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        ) {
            Icon(
                Icons.Rounded.Radio,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.navidrome_radio_start),
                fontFamily = RoundedSans
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}
