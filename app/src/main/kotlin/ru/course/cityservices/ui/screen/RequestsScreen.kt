package ru.course.cityservices.ui.screen

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.course.cityservices.domain.RequestStatus
import ru.course.cityservices.domain.DeliveryState
import ru.course.cityservices.domain.ServiceRequest
import ru.course.cityservices.ui.component.StatusBadge
import ru.course.cityservices.util.TimeFormat

@Composable
fun RequestsScreen(
    state: RequestsUiState,
    queueMessage: String?,
    onFilter: (RequestStatus?) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(all = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                modifier = Modifier.weight(weight = 1f),
                text = "Мои заявки",
                style = MaterialTheme.typography.headlineSmall,
            )
            TextButton(onClick = onBack) {
                Text(text = "Назад")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        StatusFilterChips(state.filter, onFilter)
        Spacer(modifier = Modifier.height(8.dp))
        queueMessage?.let { Text("Заявка была сохранена в очереди. $it") }
        state.readError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.syncError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = onRefresh, enabled = !state.refreshing) {
            Text(if (state.refreshing) "Обновление…" else "Обновить")
        }

        val visible = state.visible
        when {
            state.loading && visible.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(weight = 1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            visible.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(weight = 1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "Заявок пока нет")
                }
            }

            else -> {
                LazyColumn(modifier = Modifier.weight(weight = 1f)) {
                    items(items = visible, key = { it.clientRequestId }) { request ->
                        RequestCard(request = request)
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestCard(
    request: ServiceRequest,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(all = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    modifier = Modifier.weight(weight = 1f),
                    text = request.serverId?.let { "Заявка №$it" } ?: "Заявка",
                    style = MaterialTheme.typography.titleSmall,
                )
                StatusBadge(status = request.status)
            }
            Spacer(modifier = Modifier.height(height = 4.dp))
            when (request.delivery) {
                DeliveryState.PENDING -> Text("Сохранена на устройстве. Ожидает отправки.")
                DeliveryState.LEGACY -> Text("Запись из прежней версии приложения")
                DeliveryState.CONFIRMED -> Unit
            }
            Text(
                text = request.comment,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "Адрес: ${request.address}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = TimeFormat.relative(instant = request.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusFilterChips(
    selected: RequestStatus?,
    onSelect: (RequestStatus?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.horizontalScroll(state = rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        (listOf(null) + RequestStatus.entries.filter { it != RequestStatus.UNKNOWN }).forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = {
                    Text(text = option?.title ?: "Все")
                }
            )
        }
    }
}
