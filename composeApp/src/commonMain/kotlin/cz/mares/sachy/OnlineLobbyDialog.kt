package cz.mares.sachy

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OnlineRegistrationRequiredDialog(
    credentialBridge: CredentialBridge,
    onAuthenticated: (OnlinePlayerProfile, String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var nickInput by remember { mutableStateOf("") }
    var secretInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isWorking by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Online stůl • Pouze registrovaní", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Hra proti živým soupeřům u online stolu vyžaduje registrovaný účet, aby měl každý hráč ověřenou přezdívku a férové ELO. Proti botům můžeš hrát kdykoliv i bez účtu.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (credentialBridge.isSupported) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val saved = credentialBridge.loadCredentials()
                                if (saved != null) {
                                    nickInput = saved.first
                                    secretInput = saved.second
                                    errorText = null
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("🔑 Vyplnit uložený účet")
                    }
                }

                OutlinedTextField(
                    value = nickInput,
                    onValueChange = {
                        nickInput = it
                        errorText = null
                    },
                    label = { Text("Přezdívka (3 až 20 znaků)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = secretInput,
                    onValueChange = {
                        secretInput = it
                        errorText = null
                    },
                    label = { Text("Heslo nebo PIN (min. 4 znaky)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorText != null) {
                    Text(
                        text = errorText ?: "",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isWorking) return@Button
                    isWorking = true
                    errorText = null
                    scope.launch {
                        when (val res = ChessOnlineRepository.loginOrRegister(nickInput, secretInput)) {
                            is AccountActionResult.Success -> {
                                val cleanSecret = secretInput.trim()
                                if (credentialBridge.isSupported) {
                                    credentialBridge.saveCredentials(res.profile.nick, cleanSecret)
                                }
                                onAuthenticated(res.profile, cleanSecret)
                            }
                            is AccountActionResult.Error -> {
                                errorText = res.messageCz
                            }
                        }
                        isWorking = false
                    }
                },
                enabled = !isWorking
            ) {
                if (isWorking) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text("Přihlásit a otevřít salon")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Zavřít")
            }
        }
    )
}

@Composable
fun OnlineSalonDialog(
    currentProfile: OnlinePlayerProfile,
    defaultTimePreset: TimeControlPreset,
    onRoomEntered: (OnlineRoomData, PieceColor) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(0) }
    var openRooms by remember { mutableStateOf<List<OnlineRoomData>>(emptyList()) }
    var isRefreshing by remember { mutableStateOf(true) }
    var isBusyAction by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var joinCodeInput by remember { mutableStateOf("") }
    var createTableName by remember { mutableStateOf("") }
    var createIsPublic by remember { mutableStateOf(true) }
    var createColorChoice by remember { mutableStateOf(HostColorChoice.RANDOM) }
    var createClockPreset by remember {
        mutableStateOf(
            if (defaultTimePreset == TimeControlPreset.UNLIMITED) TimeControlPreset.RAPID_10_0 else defaultTimePreset
        )
    }

    suspend fun reloadOpenTables() {
        isRefreshing = true
        openRooms = OnlineRoomManager.fetchOpenPublicRooms(currentProfile)
        isRefreshing = false
    }

    LaunchedEffect(activeTab, currentProfile.nick) {
        if (activeTab == 0) {
            while (true) {
                reloadOpenTables()
                delay(4500L)
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isBusyAction) onDismiss() },
        title = {
            Column {
                Text("Šachy PM • Online salon", fontWeight = FontWeight.ExtraBold)
                Text(
                    text = "Hráč: ${currentProfile.nick} (${currentProfile.elo} ELO)",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeTab == 0,
                        onClick = {
                            activeTab = 0
                            errorMessage = null
                        },
                        label = { Text("Otevřené stoly") },
                        leadingIcon = {
                            Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = activeTab == 1,
                        onClick = {
                            activeTab = 1
                            errorMessage = null
                        },
                        label = { Text("Založit stůl") },
                        leadingIcon = {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (activeTab == 0) {
                    // Rychla hra jednim klepnutim
                    Button(
                        onClick = {
                            if (isBusyAction) return@Button
                            isBusyAction = true
                            errorMessage = null
                            scope.launch {
                                when (val res = OnlineRoomManager.quickJoinOrCreate(currentProfile, createClockPreset)) {
                                    is RoomJoinResult.Success -> onRoomEntered(res.room, res.myColor)
                                    is RoomJoinResult.Error -> errorMessage = res.messageCz
                                }
                                isBusyAction = false
                            }
                        },
                        enabled = !isBusyAction,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Rychlá hra (${createClockPreset.labelCz})", fontWeight = FontWeight.Bold)
                    }

                    // Pripojeni pres soukromy nebo verejny kod stolu
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = {
                                joinCodeInput = OnlineRoomManager.normalizeRoomCode(it)
                                errorMessage = null
                            },
                            label = { Text("Kód stolu (např. AB12CD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                if (isBusyAction) return@FilledTonalButton
                                isBusyAction = true
                                errorMessage = null
                                scope.launch {
                                    when (val res = OnlineRoomManager.joinRoomByCode(currentProfile, joinCodeInput)) {
                                        is RoomJoinResult.Success -> onRoomEntered(res.room, res.myColor)
                                        is RoomJoinResult.Error -> errorMessage = res.messageCz
                                    }
                                    isBusyAction = false
                                }
                            },
                            enabled = !isBusyAction && joinCodeInput.length >= 4,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 52.dp)
                        ) {
                            Text("Přisednout", fontWeight = FontWeight.Bold)
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Veřejné stoly čekající na soupeře:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = {
                                scope.launch { reloadOpenTables() }
                            },
                            enabled = !isRefreshing && !isBusyAction,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Obnovit stoly", modifier = Modifier.size(18.dp))
                        }
                    }

                    if (isRefreshing && openRooms.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    } else if (openRooms.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Momentálně nečeká žádný otevřený stůl. Klepni na Rychlá hra nebo založ vlastní stůl na vedlejší záložce.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (room in openRooms) {
                                val seatColor = room.openSeatColor() ?: PieceColor.BLACK
                                val presetLabel = room.timePreset.labelCz
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                            RoundedCornerShape(12.dp)
                                        )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = room.tableName.ifBlank { "Stůl #${room.roomId}" },
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${room.hostNick} (${room.hostWaitingElo()} ELO) • $presetLabel",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Volné místo: ${seatColor.titleCz} • Kód #${room.roomId}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        Spacer(Modifier.width(8.dp))

                                        Button(
                                            onClick = {
                                                if (isBusyAction) return@Button
                                                isBusyAction = true
                                                errorMessage = null
                                                scope.launch {
                                                    when (val res = OnlineRoomManager.joinRoomByCode(currentProfile, room.roomId)) {
                                                        is RoomJoinResult.Success -> onRoomEntered(res.room, res.myColor)
                                                        is RoomJoinResult.Error -> {
                                                            errorMessage = res.messageCz
                                                            reloadOpenTables()
                                                        }
                                                    }
                                                    isBusyAction = false
                                                }
                                            },
                                            enabled = !isBusyAction,
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("Hrát")
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Zalozit novy online stul
                    OutlinedTextField(
                        value = createTableName,
                        onValueChange = { createTableName = it.take(28) },
                        label = { Text("Název stolu (volitelné)") },
                        placeholder = { Text("Stůl hráče ${currentProfile.nick}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Viditelnost stolu:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = createIsPublic,
                            onClick = { createIsPublic = true },
                            leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Veřejný v salonu") }
                        )
                        FilterChip(
                            selected = !createIsPublic,
                            onClick = { createIsPublic = false },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Soukromý na kód") }
                        )
                    }

                    Text("Tvoje barva figur:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (choice in HostColorChoice.entries) {
                            FilterChip(
                                selected = createColorChoice == choice,
                                onClick = { createColorChoice = choice },
                                label = { Text(choice.labelCz) }
                            )
                        }
                    }

                    Text("Šachové hodiny:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (tc in TimeControlPreset.entries) {
                            FilterChip(
                                selected = createClockPreset == tc,
                                onClick = { createClockPreset = tc },
                                label = { Text(tc.labelCz) }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (isBusyAction) return@Button
                            isBusyAction = true
                            errorMessage = null
                            scope.launch {
                                when (
                                    val res = OnlineRoomManager.createRoom(
                                        hostProfile = currentProfile,
                                        timePreset = createClockPreset,
                                        colorChoice = createColorChoice,
                                        isPublic = createIsPublic,
                                        customTableName = createTableName
                                    )
                                ) {
                                    is RoomJoinResult.Success -> onRoomEntered(res.room, res.myColor)
                                    is RoomJoinResult.Error -> errorMessage = res.messageCz
                                }
                                isBusyAction = false
                            }
                        },
                        enabled = !isBusyAction,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isBusyAction) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Vytvořit online stůl", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusyAction
            ) {
                Text("Zavřít")
            }
        }
    )
}

@Composable
fun OnlineWaitingBanner(
    room: OnlineRoomData,
    myColor: PieceColor,
    onCopyCode: () -> Unit,
    onCancelRoom: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (room.isPublic) "Čekám na soupeře v salonu…" else "Soukromý stůl • pošli kód soupeři:",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Kód stolu: ${room.roomId} • ${room.timePreset.labelCz} • ${myColor.titleCz}",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton(
                    onClick = onCopyCode,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Kód", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onCancelRoom,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Zrušit", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun OnlineDrawOfferBanner(
    offeredByMe: Boolean,
    onAcceptDraw: () -> Unit,
    onDeclineDraw: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
    ) {
        if (offeredByMe) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Handshake,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Nabídka smíru byla odeslána soupeři…",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Default.Handshake,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Soupeř nabízí smír (remízu)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onAcceptDraw,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Text("Přijmout", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onDeclineDraw,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Text("Odmítnout", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
