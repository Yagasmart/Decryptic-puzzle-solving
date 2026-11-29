package dev.decryptic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.decryptic.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import dev.decryptic.claude.ClueReader
import dev.decryptic.data.AppLanguage
import dev.decryptic.ui.theme.LocalIsTv

@Composable
fun SettingsScreen(
    apiKey: String,
    language: AppLanguage,
    onLanguage: (AppLanguage) -> Unit,
    onSaveKey: (String) -> Unit,
    onReceive: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var key by remember(apiKey) { mutableStateOf(apiKey) }
    Column(modifier.fillMaxSize().padding(screenPadding())) {
        TopBar(stringResource(R.string.settings), onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((lang, label) in listOf(AppLanguage.HEBREW to R.string.language_hebrew, AppLanguage.ENGLISH to R.string.language_english)) {
                    if (lang == language) PrimaryButton(stringResource(label), { onLanguage(lang) }, icon = Icons.Filled.Check)
                    else SecondaryButton(stringResource(label), { onLanguage(lang) })
                }
            }
            Text(stringResource(R.string.api_key_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.api_key_explain, ClueReader.MODEL), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                label = { Text(stringResource(R.string.api_key_label)) },
                placeholder = { Text("sk-ant-…") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryButton(stringResource(R.string.save), { onSaveKey(key) })
                if (apiKey.isNotEmpty()) SecondaryButton(stringResource(R.string.remove_key), { key = ""; onSaveKey("") })
            }
            if (LocalIsTv.current) {
                Text(stringResource(R.string.api_key_tv_hint), style = MaterialTheme.typography.bodyMedium)
                SecondaryButton(stringResource(R.string.receive_from_phone), onReceive)
            }
            Text(stringResource(R.string.privacy_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
