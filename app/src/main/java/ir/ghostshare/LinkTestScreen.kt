package ir.ghostshare

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val INPUT_DEBOUNCE_MS = 150L
private const val RESOLVE_DEBOUNCE_MS = 500L

private enum class ShortLinkState { NONE, DISABLED, RESOLVING, FAILED }

@Composable
fun LinkTestScreen(
    config: GhostConfig,
    onBack: () -> Unit
) {
    var input by rememberSaveable { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    var shortLinkState by remember { mutableStateOf(ShortLinkState.NONE) }
    val resultState = produceState<LinkTester.Result>(LinkTester.Result.Empty, input, config) {
        shortLinkState = ShortLinkState.NONE
        if (input.isBlank()) {
            value = LinkTester.Result.Empty
            return@produceState
        }
        delay(INPUT_DEBOUNCE_MS)
        value = withContext(Dispatchers.Default) { LinkTester.run(config, input) }
        val links = ShortLinkResolver.findShortLinks(input)
        if (links.isEmpty()) return@produceState
        if (!config.resolveShortLinks) {
            shortLinkState = ShortLinkState.DISABLED
            return@produceState
        }
        shortLinkState = ShortLinkState.RESOLVING
        delay(RESOLVE_DEBOUNCE_MS)
        val resolved = withContext(Dispatchers.IO) { LinkTester.resolveShortLinks(links) }
        if (resolved.isEmpty()) {
            shortLinkState = ShortLinkState.FAILED
            return@produceState
        }
        value = withContext(Dispatchers.Default) { LinkTester.run(config, input, resolved) }
        shortLinkState = ShortLinkState.NONE
    }
    val result = resultState.value

    ScreenScaffold(
        title = stringResource(R.string.title_link_test),
        onBack = onBack,
        actions = {
            IconButton(onClick = { clipboard.getText()?.text?.let { input = it } }) {
                Icon(
                    painter = painterResource(R.drawable.ic_paste),
                    contentDescription = stringResource(R.string.cd_paste)
                )
            }
            IconButton(onClick = { input = "" }, enabled = input.isNotEmpty()) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.cd_clear)
                )
            }
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(stringResource(R.string.hint_link_test)) },
                minLines = 3,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.msg_test_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(Modifier.height(16.dp))
            when (shortLinkState) {
                ShortLinkState.NONE -> Unit
                ShortLinkState.DISABLED -> Message(stringResource(R.string.msg_test_short_link_off))
                ShortLinkState.RESOLVING -> Message(stringResource(R.string.msg_test_resolving))
                ShortLinkState.FAILED -> Message(stringResource(R.string.msg_test_resolve_failed))
            }
            if (shortLinkState != ShortLinkState.NONE) Spacer(Modifier.height(12.dp))
            when (result) {
                LinkTester.Result.Empty -> Unit
                LinkTester.Result.NoLink -> Message(stringResource(R.string.msg_test_no_link))
                LinkTester.Result.Excluded -> Message(stringResource(R.string.msg_test_excluded))
                LinkTester.Result.Unchanged -> Message(stringResource(R.string.msg_test_nothing))
                is LinkTester.Result.Cleaned -> {
                    ResultCard(stringResource(R.string.label_result)) {
                        SelectionContainer {
                            Text(result.text, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    ResultCard(stringResource(R.string.label_removed)) {
                        val fragmentLabel = stringResource(R.string.label_url_fragment)
                        val redirectLabel = stringResource(R.string.label_redirect_replaced)
                        val shortLinkLabel = stringResource(R.string.label_short_link_resolved)
                        result.items.forEachIndexed { index, item ->
                            if (index > 0) Spacer(Modifier.height(8.dp))
                            val lines = ArrayList<String>()
                            if (item.shortLinkResolved) lines.add(shortLinkLabel)
                            if (item.redirected) lines.add(redirectLabel)
                            if (item.removed.isNotEmpty()) lines.add(item.removed.joinToString(", "))
                            if (item.fragmentRemoved) lines.add(fragmentLabel)
                            Text(
                                text = lines.joinToString("\n").ifEmpty { "-" },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun ResultCard(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}
