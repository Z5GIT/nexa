package ir.nexa.messenger

import android.os.Bundle
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PeopleAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import android.net.wifi.p2p.WifiP2pInfo
import ir.nexa.messenger.data.local.NexaDatabase
import ir.nexa.messenger.data.repository.MessageRepository
import ir.nexa.messenger.security.AndroidAtRestCipher
import ir.nexa.messenger.transport.NearbyDiscoveryManager
import ir.nexa.messenger.transport.NearbyPeer
import ir.nexa.messenger.transport.NearbyPermissions
import ir.nexa.messenger.transport.TransportKind
import ir.nexa.messenger.transport.protocol.FramedConnection
import ir.nexa.messenger.transport.protocol.SecurePeerSession
import kotlinx.coroutines.launch
import java.io.Closeable
import java.util.UUID

private val NexaBackground = Color(0xFF101216)
private val NexaPanel = Color(0xFF20232B)
private val NexaPanelSoft = Color(0xFF1A1D24)
private val NexaBlue = Color(0xFF80C8FF)
private val NexaBlueDeep = Color(0xFF243E5A)
private val NexaText = Color(0xFFF4F5F8)
private val NexaMuted = Color(0xFFA8ABB6)
private val NexaDivider = Color(0xFF2A2D35)
private val NexaGreen = Color(0xFF27C986)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.rgb(16, 18, 22)
        window.navigationBarColor = android.graphics.Color.rgb(16, 18, 22)
        setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    NexaApp()
                }
            }
        }
    }
}

private enum class MainTab { CHATS, CONTACTS, DEVICES, SETTINGS }
private enum class AvatarType { PERSON, GROUP, COMPUTER }

private data class Contact(
    val name: String,
    val color: Color,
    val online: Boolean = false
)

private data class ChatPreview(
    val id: Int,
    val title: String,
    val preview: String,
    val time: String,
    val unread: Int,
    val color: Color,
    val avatarType: AvatarType = AvatarType.PERSON,
    val isVoice: Boolean = false
)

private data class ChatMessage(
    val text: String,
    val time: String,
    val mine: Boolean
)

@Composable
private fun NexaApp() {
    var selectedTab by remember { mutableStateOf(MainTab.CHATS) }
    var openedChat by remember { mutableStateOf<ChatPreview?>(null) }
    var showAddContact by remember { mutableStateOf(false) }
    var liveSession by remember { mutableStateOf<SecurePeerSession?>(null) }
    val liveMessages = remember { mutableStateListOf<ChatMessage>() }
    var liveConnectionStatus by remember { mutableStateOf("اتصال امن محلی برقرار شد") }
    val appScope = rememberCoroutineScope()
    val appContext = LocalContext.current
    val nearbyManager = remember(appContext) { NearbyDiscoveryManager(appContext) }
    DisposableEffect(nearbyManager) {
        onDispose { nearbyManager.close() }
    }
    DisposableEffect(liveSession) {
        onDispose { liveSession?.close() }
    }
    val contacts = remember {
        mutableStateListOf(
            Contact("آرمان", Color(0xFF8747D8), true),
            Contact("سارا", Color(0xFF159C75), true),
            Contact("نیما", Color(0xFF3977E8)),
            Contact("رها", Color(0xFFD83276)),
            Contact("رضا", Color(0xFFB36A42)),
            Contact("مریم", Color(0xFFB54BD0), true),
            Contact("علی", Color(0xFF248EAA))
        )
    }
    val chats = remember {
        mutableStateListOf(
            ChatPreview(1, "آرمان", "فایل‌ها رو دریافت کردم", "۱۴:۳۲", 2, Color(0xFF3977E8)),
            ChatPreview(2, "گروه برنامه‌نویسی", "سارا: نسخه جدید آماده‌ست", "۱۳:۵۸", 5, Color(0xFF159C9A), AvatarType.COMPUTER),
            ChatPreview(3, "سارا", "پیام صوتی", "دیروز", 0, Color(0xFFD83276), isVoice = true),
            ChatPreview(4, "نیما", "فردا تستش کنیم؟", "شنبه", 0, Color(0xFF25A65A)),
            ChatPreview(5, "رها", "عکس‌ها رو فرستادم", "جمعه", 0, Color(0xFFD83276))
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF12151A), NexaBackground, Color(0xFF11141A))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            if (openedChat != null) {
                val isLiveConversation = openedChat!!.id == -100
                ConversationPage(
                    chat = openedChat!!,
                    session = if (isLiveConversation) liveSession else null,
                    liveMessages = liveMessages,
                    connectionStatus = liveConnectionStatus,
                    onSendText = { text -> liveSession?.sendText(text) ?: false },
                    onBack = { openedChat = null }
                )
            } else {
                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        MainTab.CHATS -> ChatListPage(
                            chats = chats,
                            contacts = contacts,
                            onOpenChat = { openedChat = it },
                            onAddContact = { showAddContact = true },
                            onOpenDevices = { selectedTab = MainTab.DEVICES }
                        )
                        MainTab.CONTACTS -> ContactsPage(
                            contacts = contacts,
                            onAddContact = { showAddContact = true },
                            onOpenContact = { person ->
                                val existing = chats.firstOrNull { it.title == person.name }
                                openedChat = existing ?: ChatPreview(
                                    id = 100 + contacts.indexOf(person),
                                    title = person.name,
                                    preview = "گفت‌وگوی جدید",
                                    time = "",
                                    unread = 0,
                                    color = person.color
                                )
                            }
                        )
                        MainTab.DEVICES -> DevicesPage(
                            manager = nearbyManager,
                            scope = appScope,
                            onSessionReady = { session, peer ->
                                liveSession?.close()
                                liveSession = session
                                liveMessages.clear()
                                openedChat = ChatPreview(
                                    id = -100,
                                    title = peer.displayName,
                                    preview = "اتصال امن محلی برقرار شد",
                                    time = "",
                                    unread = 0,
                                    color = Color(0xFF3977E8)
                                )
                            },
                            onIncomingMessage = { text ->
                                liveMessages.add(ChatMessage(text, "اکنون", false))
                            },
                            onOutgoingMessage = { text ->
                                liveMessages.add(ChatMessage(text, "اکنون", true))
                            },
                            onSessionStatus = {
                                liveConnectionStatus = it
                                if (it.startsWith("ارتباط قطع شد:")) liveSession = null
                            }
                        )
                        MainTab.SETTINGS -> SettingsPage()
                    }
                }
                BottomNavigation(selectedTab = selectedTab, onSelect = { selectedTab = it })
            }
        }

        if (showAddContact) {
            AddContactDialog(
                onDismiss = { showAddContact = false },
                onAdd = { name ->
                    val cleaned = name.trim()
                    if (cleaned.isNotEmpty() && contacts.none { it.name == cleaned }) {
                        contacts.add(0, Contact(cleaned, Color(0xFF4779D8)))
                    }
                    showAddContact = false
                }
            )
        }
    }
}

@Composable
private fun ChatListPage(
    chats: List<ChatPreview>,
    contacts: List<Contact>,
    onOpenChat: (ChatPreview) -> Unit,
    onAddContact: () -> Unit,
    onOpenDevices: () -> Unit
) {
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 22.dp, top = 7.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "گفت‌وگوها",
                        color = NexaText,
                        fontSize = 29.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(NexaGreen))
                        Spacer(Modifier.width(7.dp))
                        Text("کاملاً آفلاین", color = NexaMuted, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { searchOpen = !searchOpen; query = "" }) {
                    Icon(Icons.Filled.Search, contentDescription = "جست‌وجو", tint = NexaText, modifier = Modifier.size(29.dp))
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "بیشتر", tint = NexaText, modifier = Modifier.size(27.dp))
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = NexaPanel
                    ) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("افزودن مخاطب", color = NexaText) },
                            onClick = { menuOpen = false; onAddContact() },
                            leadingIcon = { Icon(Icons.Filled.PersonAdd, null, tint = NexaBlue) }
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("دستگاه‌های نزدیک", color = NexaText) },
                            onClick = { menuOpen = false; onOpenDevices() },
                            leadingIcon = { Icon(Icons.Filled.Devices, null, tint = NexaBlue) }
                        )
                    }
                }
            }

            AnimatedVisibility(visible = searchOpen) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    singleLine = true,
                    placeholder = { Text("جست‌وجوی گفت‌وگوها", color = NexaMuted) },
                    shape = RoundedCornerShape(18.dp)
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)
            ) {
                item {
                    DeviceConnectCard(onFindDevices = onOpenDevices)
                    Spacer(Modifier.height(22.dp))
                    QuickContacts(
                        contacts = contacts,
                        onAdd = onAddContact,
                        onOpenContact = { person ->
                            val chat = chats.firstOrNull { it.title == person.name } ?: ChatPreview(
                                id = 200 + contacts.indexOf(person),
                                title = person.name,
                                preview = "گفت‌وگوی جدید",
                                time = "",
                                unread = 0,
                                color = person.color
                            )
                            onOpenChat(chat)
                        }
                    )
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = NexaDivider, thickness = 1.dp)
                }
                items(chats.filter { it.title.contains(query, ignoreCase = true) || it.preview.contains(query, ignoreCase = true) }, key = { it.id }) { chat ->
                    ChatRow(chat = chat, onClick = { onOpenChat(chat) })
                }
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(start = 24.dp, end = 22.dp, bottom = 22.dp)
                .size(78.dp)
                .clickable(onClick = onAddContact),
            shape = CircleShape,
            color = NexaBlue,
            shadowElevation = 8.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Edit, contentDescription = "گفت‌وگوی جدید", tint = Color(0xFF101820), modifier = Modifier.size(31.dp))
            }
        }
    }
}

@Composable
private fun DeviceConnectCard(onFindDevices: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 15.dp),
        shape = RoundedCornerShape(31.dp),
        color = NexaPanel,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 17.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onFindDevices,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NexaBlue, contentColor = Color(0xFF0D1720)),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 15.dp, vertical = 13.dp)
            ) {
                Text("پیدا کردن دستگاه‌ها", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text("اتصال به دستگاه‌های نزدیک", color = NexaText, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(5.dp))
                Text("بدون اینترنت، بدون سرور", color = NexaMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Filled.Bluetooth, contentDescription = "بلوتوث", tint = NexaBlue, modifier = Modifier.size(29.dp))
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Filled.Wifi, contentDescription = "وای‌فای", tint = NexaBlue, modifier = Modifier.size(29.dp))
        }
    }
}

@Composable
private fun QuickContacts(
    contacts: List<Contact>,
    onAdd: () -> Unit,
    onOpenContact: (Contact) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        QuickContactItem(name = "افزودن", color = Color(0xFF283142), isAdd = true, onClick = onAdd)
        contacts.take(4).forEach { contact ->
            QuickContactItem(name = contact.name, color = contact.color, onClick = { onOpenContact(contact) })
        }
    }
}

@Composable
private fun QuickContactItem(
    name: String,
    color: Color,
    isAdd: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier.width(78.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(72.dp).clip(CircleShape).background(color),
            contentAlignment = Alignment.Center
        ) {
            if (isAdd) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = NexaText, modifier = Modifier.size(39.dp))
            } else {
                Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White.copy(alpha = 0.78f), modifier = Modifier.size(48.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(name, color = NexaText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ChatRow(chat: ChatPreview, onClick: () -> Unit) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 22.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(color = chat.color, type = chat.avatarType, size = 58.dp)
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(chat.title, color = NexaText, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (chat.isVoice) {
                        Icon(Icons.Filled.Mic, contentDescription = "پیام صوتی", tint = NexaMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(chat.preview, color = NexaMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.Center) {
                Text(chat.time, color = NexaMuted, fontSize = 12.sp)
                if (chat.unread > 0) {
                    Spacer(Modifier.height(7.dp))
                    Box(
                        modifier = Modifier.size(29.dp).clip(CircleShape).background(NexaBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(chat.unread.toString(), color = Color(0xFF10202B), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        HorizontalDivider(color = NexaDivider, thickness = 0.8.dp, modifier = Modifier.padding(start = 22.dp, end = 22.dp))
    }
}

@Composable
private fun Avatar(color: Color, type: AvatarType, size: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center
    ) {
        val icon = when (type) {
            AvatarType.PERSON -> Icons.Filled.Person
            AvatarType.GROUP -> Icons.Filled.Groups
            AvatarType.COMPUTER -> Icons.Filled.Computer
        }
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(size * 0.67f))
    }
}

@Composable
private fun ContactsPage(
    contacts: List<Contact>,
    onAddContact: () -> Unit,
    onOpenContact: (Contact) -> Unit
) {
    var query by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        PageHeader(title = "مخاطبین", actionIcon = Icons.Filled.PersonAdd, actionDescription = "افزودن مخاطب", onAction = onAddContact)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
            singleLine = true,
            placeholder = { Text("جست‌وجوی مخاطب", color = NexaMuted) },
            shape = RoundedCornerShape(18.dp)
        )
        LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)) {
            items(contacts.filter { it.name.contains(query, ignoreCase = true) }, key = { it.name }) { person ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenContact(person) }.padding(horizontal = 22.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(person.color, AvatarType.PERSON, 52.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text(person.name, color = NexaText, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        Text(if (person.online) "در دسترس" else "مخاطب محلی", color = if (person.online) NexaGreen else NexaMuted, fontSize = 12.sp)
                    }
                    if (person.online) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(NexaGreen))
                    }
                }
                HorizontalDivider(color = NexaDivider, modifier = Modifier.padding(horizontal = 22.dp))
            }
        }
    }
}

@Composable
private fun DevicesPage(
    manager: NearbyDiscoveryManager,
    scope: kotlinx.coroutines.CoroutineScope,
    onSessionReady: (SecurePeerSession, NearbyPeer) -> Unit,
    onIncomingMessage: (String) -> Unit,
    onOutgoingMessage: (String) -> Unit,
    onSessionStatus: (String) -> Unit
) {
    val context = LocalContext.current
    DisposableEffect(manager) {
        onDispose { manager.stopDiscovery() }
    }
    val repository = remember(context) {
        MessageRepository(NexaDatabase.get(context).messageDao(), AndroidAtRestCipher())
    }
    val localDeviceId = remember(context) {
        val prefs = context.getSharedPreferences("nexa_identity", Context.MODE_PRIVATE)
        prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("device_id", it).apply()
        }
    }

    var peers by remember { mutableStateOf<List<NearbyPeer>>(emptyList()) }
    var status by remember { mutableStateOf("برای شروع، دستگاه‌های نزدیک را جست‌وجو کنید.") }
    var isScanning by remember { mutableStateOf(false) }
    var pendingPeer by remember { mutableStateOf<NearbyPeer?>(null) }
    var pendingSession by remember { mutableStateOf<SecurePeerSession?>(null) }
    var verificationCode by remember { mutableStateOf("") }
    var verificationInput by remember { mutableStateOf("") }
    var localCodeConfirmed by remember { mutableStateOf(false) }
    var showPairingDialog by remember { mutableStateOf(false) }
    var openingWifiSocket by remember { mutableStateOf(false) }
    var pairingAttemptId by remember { mutableStateOf("") }
    var pendingPermissionFlow by remember { mutableStateOf("discovery") }
    val deliverIncomingMessage = onIncomingMessage
    val deliverOutgoingMessage = onOutgoingMessage
    val deliverSessionStatus = onSessionStatus

    fun reportStatus(message: String) {
        status = message
        deliverSessionStatus(message)
    }

    fun attachSocket(peer: NearbyPeer, input: java.io.InputStream, output: java.io.OutputStream, closeable: Closeable) {
        // A newly accepted socket replaces any incomplete pairing attempt.
        pairingAttemptId = UUID.randomUUID().toString()
        val attemptId = pairingAttemptId
        pendingSession?.close()
        pendingSession = null
        pendingPeer = peer
        verificationCode = ""
        verificationInput = ""
        localCodeConfirmed = false
        showPairingDialog = false

        val connection = FramedConnection(
            input = input,
            output = output,
            closeable = closeable,
            scope = scope,
            onFrame = {},
            onClosed = { failure ->
                if (failure != null) scope.launch {
                    if (pairingAttemptId == attemptId) {
                        reportStatus("ارتباط قطع شد: ${failure.message ?: "خطای انتقال"}")
                    }
                }
            }
        )
        var createdSession: SecurePeerSession? = null
        val session = SecurePeerSession(
            connection = connection,
            initialConversationId = "",
            localDeviceId = localDeviceId,
            repository = repository,
            scope = scope,
            callbacks = object : SecurePeerSession.Callbacks {
                override fun onVerificationCode(code: String) {
                    scope.launch {
                        if (pairingAttemptId != attemptId) return@launch
                        verificationCode = code
                        verificationInput = ""
                        localCodeConfirmed = false
                        showPairingDialog = true
                        status = "کد امنیتی دو گوشی را با هم مقایسه کنید."
                    }
                }

                override fun onPeerVerified() {
                    scope.launch {
                        val confirmedSession = createdSession
                        val confirmedPeer = pendingPeer
                        if (pairingAttemptId == attemptId && confirmedSession != null &&
                            pendingSession === confirmedSession && confirmedPeer != null
                        ) {
                            manager.stopDiscovery()
                            pendingSession = null
                            pendingPeer = null
                            showPairingDialog = false
                            reportStatus("هویت هر دو دستگاه تأیید شد؛ گفت‌وگوی امن آماده است.")
                            onSessionReady(confirmedSession, confirmedPeer)
                        }
                    }
                }

                override fun onIncomingMessage(text: String, createdAtEpochMs: Long) {
                    scope.launch {
                        if (pairingAttemptId == attemptId) deliverIncomingMessage(text)
                    }
                }

                override fun onOutgoingMessage(text: String, createdAtEpochMs: Long) {
                    scope.launch {
                        if (pairingAttemptId == attemptId) {
                            deliverOutgoingMessage(text)
                        }
                    }
                }

                override fun onStatus(message: String) {
                    scope.launch {
                        if (pairingAttemptId == attemptId) reportStatus(message)
                    }
                }

                override fun onFailure(error: Throwable) {
                    scope.launch {
                        if (pairingAttemptId == attemptId) {
                            reportStatus("خطا: ${error.message ?: error.javaClass.simpleName}")
                        }
                    }
                }
            }
        )
        createdSession = session
        pendingSession = session
        session.start()
        status = "ارتباط برقرار شد؛ در انتظار تأیید کد امنیتی."
    }

    val listener = remember(manager, repository, localDeviceId) {
        object : NearbyDiscoveryManager.Listener {
            override fun onPeersChanged(peersFound: List<NearbyPeer>) {
                peers = peersFound
            }

            override fun onStatus(message: String) {
                status = message
                if (message.contains("تمام شد") || message.contains("مجوز") || message.contains("در دسترس نیست")) {
                    isScanning = false
                }
            }

            override fun onWifiDirectConnectionInfo(info: WifiP2pInfo) {
                val peer = pendingPeer?.takeIf { it.transport == TransportKind.WIFI_DIRECT }
                    ?: NearbyPeer(
                        id = "wifi:incoming:${info.groupOwnerAddress?.hostAddress ?: "peer"}",
                        displayName = "دستگاه Wi‑Fi Direct",
                        transport = TransportKind.WIFI_DIRECT,
                        address = info.groupOwnerAddress?.hostAddress ?: "group-owner"
                    )
                if (!openingWifiSocket) {
                    pendingPeer = peer
                    openingWifiSocket = true
                    status = "ساخت کانال محلی Wi‑Fi Direct..."
                    manager.openWifiDataSocket(
                        info = info,
                        scope = scope,
                        onConnected = { socket ->
                            scope.launch { attachSocket(peer, socket.getInputStream(), socket.getOutputStream(), socket) }
                        },
                        onFailure = { error -> scope.launch {
                            openingWifiSocket = false
                            status = "اتصال Wi‑Fi Direct ناموفق بود: ${error.message ?: "خطای شبکه محلی"}"
                        } }
                    )
                }
            }
        }
    }

    fun beginDiscovery() {
        status = "در حال جست‌وجوی Bluetooth و Wi‑Fi Direct..."
        isScanning = true
        manager.startDiscovery(listener)
    }

    val discoverableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_CANCELED) {
            status = "این گوشی برای دریافت اتصال بلوتوث آماده است."
            manager.startBluetoothServer(
                scope = scope,
                onConnected = { socket ->
                    scope.launch {
                        val peer = NearbyPeer(
                            id = "bt:incoming:${System.currentTimeMillis()}",
                            displayName = "دستگاه بلوتوثی متصل",
                            transport = TransportKind.BLUETOOTH_CLASSIC,
                            address = "incoming"
                        )
                        attachSocket(peer, socket.inputStream, socket.outputStream, socket)
                    }
                },
                onFailure = { error -> scope.launch { status = "سرور بلوتوث شروع نشد: ${error.message ?: "خطا"}" } }
            )
        } else {
            status = "قابلیت قابل‌مشاهده‌بودن بلوتوث لغو شد."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.isNotEmpty() && results.values.all { it }) {
            when (pendingPermissionFlow) {
                "receive" -> {
                    val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                        putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
                    }
                    discoverableLauncher.launch(intent)
                }
                else -> beginDiscovery()
            }
        } else {
            status = "برای این عملیات، مجوزهای لازم باید فعال باشند."
        }
    }

    Column(Modifier.fillMaxSize()) {
        PageHeader(title = "دستگاه‌ها", actionIcon = Icons.Filled.Info, actionDescription = "اطلاعات", onAction = {
            status = "NEXA از Bluetooth Classic و Wi‑Fi Direct استفاده می‌کند. اینترنت و سرور مرکزی لازم نیست؛ برای Wi‑Fi Direct از سوکت محلی استفاده می‌شود."
        })
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.size(86.dp).clip(CircleShape).background(NexaBlueDeep),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Devices, contentDescription = null, tint = NexaBlue, modifier = Modifier.size(45.dp))
            }
            Spacer(Modifier.height(13.dp))
            Text("اتصال به دستگاه‌های نزدیک", color = NexaText, fontWeight = FontWeight.Bold, fontSize = 21.sp)
            Spacer(Modifier.height(6.dp))
            Text("بدون اینترنت، بدون سرور مرکزی", color = NexaMuted, fontSize = 13.sp)
            Spacer(Modifier.height(17.dp))
            DeviceMethodCard(Icons.Filled.Bluetooth, "Bluetooth Classic", "برای کشف و اتصال مستقیم در فاصله نزدیک")
            Spacer(Modifier.height(10.dp))
            DeviceMethodCard(Icons.Filled.Wifi, "Wi‑Fi Direct", "برای انتقال محلی با سرعت بالاتر")
            Spacer(Modifier.height(15.dp))
            Button(
                onClick = {
                    val missing = NearbyPermissions.missingRuntimePermissions(context)
                    pendingPermissionFlow = "discovery"
                    if (missing.isEmpty()) beginDiscovery()
                    else permissionLauncher.launch(missing.toTypedArray())
                },
                colors = ButtonDefaults.buttonColors(containerColor = NexaBlue, contentColor = Color(0xFF0D1720)),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color(0xFF0D1720),
                            strokeWidth = 2.dp
                        )
                    }
                    Text(
                        if (isScanning) "در حال جست‌وجو..." else "جست‌وجوی دستگاه‌های اطراف",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButtonCompat(
                text = "فعال‌کردن دریافت اتصال بلوتوث",
                onClick = {
                    val missing = NearbyPermissions.missingRuntimePermissions(context, includeBluetoothAdvertise = true)
                    pendingPermissionFlow = "receive"
                    if (missing.isNotEmpty()) {
                        permissionLauncher.launch(missing.toTypedArray())
                    } else {
                        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
                        }
                        discoverableLauncher.launch(intent)
                    }
                }
            )
            Spacer(Modifier.height(10.dp))
            Surface(color = NexaPanel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Text(status, color = NexaMuted, fontSize = 12.sp, modifier = Modifier.padding(13.dp), textAlign = TextAlign.End)
            }
        }
        if (peers.isNotEmpty()) {
            Text("دستگاه‌های پیدا شده (${peers.size})", color = NexaText, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)) {
                items(peers, key = { it.id }) { peer ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            pendingPeer = peer
                            openingWifiSocket = false
                            status = "در حال اتصال به ${peer.displayName}..."
                            when (peer.transport) {
                                TransportKind.BLUETOOTH_CLASSIC -> {
                                    val job = manager.connectBluetoothPeer(
                                        peer = peer,
                                        scope = scope,
                                        onConnected = { socket ->
                                            scope.launch { attachSocket(peer, socket.inputStream, socket.outputStream, socket) }
                                        },
                                        onFailure = { error -> scope.launch { status = "اتصال بلوتوث ناموفق بود: ${error.message ?: "خطا"}" } }
                                    )
                                    if (job == null) status = "این دستگاه با بلوتوث قابل اتصال نیست."
                                }
                                TransportKind.WIFI_DIRECT -> manager.connectWifiPeer(
                                    address = peer.address,
                                    onStarted = { status = "درخواست اتصال Wi‑Fi Direct ارسال شد؛ منتظر تأیید دستگاه مقابل..." },
                                    onFailure = { status = it }
                                )
                            }
                        }.padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (peer.transport == TransportKind.WIFI_DIRECT) "Wi‑Fi" else "Bluetooth", color = NexaBlue, fontSize = 11.sp)
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(peer.displayName, color = NexaText, fontWeight = FontWeight.SemiBold)
                            Text("برای اتصال لمس کنید", color = NexaMuted, fontSize = 11.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Icon(Icons.Filled.Devices, contentDescription = null, tint = NexaBlue, modifier = Modifier.size(29.dp))
                    }
                    HorizontalDivider(color = NexaDivider, modifier = Modifier.padding(horizontal = 20.dp))
                }
            }
        }
    }

    if (showPairingDialog && verificationCode.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { /* Verification cannot be skipped to enter the chat. */ },
            containerColor = NexaPanel,
            title = { Text("تأیید هویت دستگاه", color = NexaText) },
            text = {
                Column(horizontalAlignment = Alignment.End) {
                    Text("کد زیر را با کدی که روی گوشی مقابل نمایش داده شده مقایسه کنید.", color = NexaMuted)
                    Spacer(Modifier.height(12.dp))
                    Text(verificationCode.chunked(2).joinToString(" "), color = NexaBlue, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = verificationInput,
                        onValueChange = { verificationInput = it.filter(Char::isLetterOrDigit).uppercase().take(12) },
                        singleLine = true,
                        label = { Text("کد نمایش‌داده‌شده در گوشی مقابل") },
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val session = pendingSession
                    if (session != null && session.confirmPeerCode(verificationInput)) {
                        localCodeConfirmed = true
                        reportStatus("کد این گوشی پذیرفته شد؛ در انتظار تأیید گوشی مقابل...")
                    } else {
                        status = "کد تأیید یکسان نیست؛ کد را دوباره بررسی کنید."
                    }
                }, enabled = verificationInput.length == 12 && !localCodeConfirmed) {
                    Text(if (localCodeConfirmed) "در انتظار تأیید گوشی مقابل..." else "تأیید کد", color = NexaBlue)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pairingAttemptId = UUID.randomUUID().toString()
                    pendingSession?.close()
                    pendingSession = null
                    pendingPeer = null
                    verificationCode = ""
                    verificationInput = ""
                    localCodeConfirmed = false
                    showPairingDialog = false
                    status = "فرایند جفت‌سازی لغو شد."
                }) { Text("لغو", color = NexaMuted) }
            }
        )
    }
}

@Composable
private fun OutlinedButtonCompat(text: String, onClick: () -> Unit) {
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp)
    ) {
        Text(text, color = NexaText, fontSize = 13.sp)
    }
}

@Composable
private fun DeviceMethodCard(icon: ImageVector, title: String, subtitle: String) {
    Surface(color = NexaPanel, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = NexaBlue, modifier = Modifier.size(31.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(title, color = NexaText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(subtitle, color = NexaMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SettingsPage() {
    var notifications by remember { mutableStateOf(true) }
    var vibration by remember { mutableStateOf(true) }
    var readReceipts by remember { mutableStateOf(false) }
    var selectedSetting by remember { mutableStateOf<Pair<String, String>?>(null) }
    Column(Modifier.fillMaxSize()) {
        PageHeader(title = "تنظیمات")
        Surface(
            color = NexaPanel,
            shape = RoundedCornerShape(25.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(Color(0xFF3977E8), AvatarType.PERSON, 62.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("پروفایل من", color = NexaText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("حساب محلی این دستگاه", color = NexaMuted, fontSize = 13.sp)
                }
            }
        }
        SettingsSwitchRow(Icons.Filled.Notifications, "اعلان‌ها", "نمایش اعلان پیام‌های جدید", notifications) { notifications = it }
        SettingsSwitchRow(Icons.Filled.Mic, "لرزش", "بازخورد لرزشی هنگام دریافت پیام", vibration) { vibration = it }
        SettingsSwitchRow(Icons.Filled.Check, "تأیید خواندن", "نمایش وضعیت خوانده‌شدن پیام‌ها", readReceipts) { readReceipts = it }
        SettingsActionRow(Icons.Filled.Lock, "حریم خصوصی و امنیت", "قفل برنامه و تنظیمات امنیتی") {
            selectedSetting = "حریم خصوصی و امنیت" to "متن پیام‌ها در ارتباط با AES-GCM رمزنگاری می‌شود و کد تأیید همتا باید در هر دو دستگاه یکسان باشد. قفل برنامه هنوز پیاده‌سازی نشده است."
        }
        SettingsActionRow(Icons.Filled.Storage, "داده‌ها و ذخیره‌سازی", "مدیریت فایل‌ها و فضای مصرفی") {
            selectedSetting = "داده‌ها و ذخیره‌سازی" to "پیام‌های متنی در Room ذخیره می‌شوند و متن آن‌ها پیش از ذخیره با کلید Android Keystore رمزنگاری می‌شود. بازیابی تاریخچه در رابط هنوز تکمیل نشده است."
        }
        SettingsActionRow(Icons.Filled.Shield, "درباره NEXA", "نسخه ۰٫۳ · هسته ارتباط محلی") {
            selectedSetting = "درباره NEXA" to "NEXA یک پیام‌رسان محلی و بدون نیاز به سرور مرکزی است. ارسال متن از Bluetooth Classic و Wi‑Fi Direct در نسخه توسعه‌ای پیاده‌سازی شده است."
        }
        Spacer(Modifier.height(12.dp))
        Text("NEXA · پیام‌رسان محلی", color = NexaMuted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
    selectedSetting?.let { (title, message) ->
        AlertDialog(
            onDismissRequest = { selectedSetting = null },
            containerColor = NexaPanel,
            title = { Text(title, color = NexaText) },
            text = { Text(message, color = NexaMuted) },
            confirmButton = { TextButton(onClick = { selectedSetting = null }) { Text("باشه", color = NexaBlue) } }
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Switch(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text(title, color = NexaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = NexaMuted, fontSize = 11.sp)
        }
        Spacer(Modifier.width(13.dp))
        Icon(icon, contentDescription = null, tint = NexaBlue, modifier = Modifier.size(23.dp))
    }
}

@Composable
private fun SettingsActionRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 22.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = NexaMuted, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text(title, color = NexaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = NexaMuted, fontSize = 11.sp)
        }
        Spacer(Modifier.width(13.dp))
        Icon(icon, contentDescription = null, tint = NexaBlue, modifier = Modifier.size(23.dp))
    }
}

@Composable
private fun PageHeader(
    title: String,
    actionIcon: ImageVector? = null,
    actionDescription: String = "",
    onAction: () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = NexaText, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        if (actionIcon != null) {
            IconButton(onClick = onAction) {
                Icon(actionIcon, contentDescription = actionDescription, tint = NexaBlue, modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
private fun BottomNavigation(selectedTab: MainTab, onSelect: (MainTab) -> Unit) {
    Surface(
        color = Color(0xFF1C1F27),
        shape = RoundedCornerShape(topStart = 29.dp, topEnd = 29.dp, bottomStart = 0.dp, bottomEnd = 0.dp),
        modifier = Modifier.fillMaxWidth(),
        tonalElevation = 3.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavigationItem(MainTab.CHATS, selectedTab, "گفت‌وگوها", Icons.Filled.ChatBubble, onSelect)
            NavigationItem(MainTab.CONTACTS, selectedTab, "مخاطبین", Icons.Filled.PeopleAlt, onSelect)
            NavigationItem(MainTab.DEVICES, selectedTab, "دستگاه‌ها", Icons.Filled.Devices, onSelect)
            NavigationItem(MainTab.SETTINGS, selectedTab, "تنظیمات", Icons.Filled.Settings, onSelect)
        }
    }
}

@Composable
private fun NavigationItem(
    tab: MainTab,
    selectedTab: MainTab,
    label: String,
    icon: ImageVector,
    onSelect: (MainTab) -> Unit
) {
    val selected = tab == selectedTab
    Column(
        modifier = Modifier.width(82.dp).clip(RoundedCornerShape(25.dp)).clickable { onSelect(tab) }.padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(25.dp))
                .background(if (selected) NexaBlueDeep else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = if (selected) NexaBlue else NexaMuted, modifier = Modifier.size(27.dp))
        }
        Spacer(Modifier.height(5.dp))
        Text(label, color = if (selected) NexaBlue else NexaMuted, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun ConversationPage(
    chat: ChatPreview,
    session: SecurePeerSession?,
    liveMessages: List<ChatMessage>,
    connectionStatus: String,
    onSendText: suspend (String) -> Boolean,
    onBack: () -> Unit
) {
    var actionInfo by remember { mutableStateOf<Pair<String, String>?>(null) }
    var draft by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    val sendScope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "بازگشت", tint = NexaText)
            }
            Avatar(chat.color, chat.avatarType, 42.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).clickable { actionInfo = "اطلاعات گفت‌وگو" to "اطلاعات مخاطب و جزئیات اتصال در مرحله بک‌اند تکمیل می‌شود." }, horizontalAlignment = Alignment.End) {
                Text(chat.title, color = NexaText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(if (session != null) connectionStatus else "پیش‌نمایش گفت‌وگو", color = if (session != null) NexaGreen else NexaMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { actionInfo = "تماس صوتی" to "قابلیت تماس در نسخه فعلی رابط کاربری فعال نیست." }) {
                Icon(Icons.Filled.Call, contentDescription = "تماس", tint = NexaBlue)
            }
            IconButton(onClick = { actionInfo = "اطلاعات گفت‌وگو" to "جزئیات مخاطب و اتصال در مرحله بعد تکمیل می‌شود." }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "بیشتر", tint = NexaText)
            }
        }
        HorizontalDivider(color = NexaDivider)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (session == null) {
                Text(
                    "برای ارسال پیام، ابتدا از بخش «دستگاه‌ها» به یک گوشی متصل شوید.",
                    color = NexaMuted,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 36.dp)
                )
            } else if (liveMessages.isEmpty()) {
                Text(
                    "گفت‌وگو آماده است. اولین پیام را ارسال کنید.",
                    color = NexaMuted,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 36.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 15.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(liveMessages) { message -> MessageBubble(message) }
                }
            }
        }
        Surface(color = NexaPanelSoft, shape = RoundedCornerShape(29.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(Modifier.padding(horizontal = 7.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(enabled = false, onClick = { }) {
                    Icon(Icons.Filled.EmojiEmotions, contentDescription = "ایموجی", tint = NexaMuted)
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 10.dp),
                    enabled = session != null && !isSending,
                    textStyle = TextStyle(
                        color = if (session != null) NexaText else NexaMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Right
                    ),
                    singleLine = true,
                    decorationBox = { inner ->
                        Box {
                            if (draft.isEmpty()) {
                                Text(
                                    if (session != null) "پیام بنویسید..." else "برای ارسال، ابتدا متصل شوید",
                                    color = NexaMuted,
                                    fontSize = 14.sp
                                )
                            }
                            inner()
                        }
                    }
                )
                IconButton(enabled = false, onClick = { }) {
                    Icon(Icons.Filled.AttachFile, contentDescription = "پیوست", tint = NexaMuted)
                }
                Surface(
                    shape = CircleShape,
                    color = if (session != null && draft.isNotBlank() && !isSending) NexaBlue else NexaPanel,
                    modifier = Modifier.size(43.dp).clickable(
                        enabled = session != null && draft.isNotBlank() && !isSending
                    ) {
                        val text = draft.trim()
                        if (text.isNotEmpty()) {
                            isSending = true
                            sendScope.launch {
                                try {
                                    if (onSendText(text)) draft = ""
                                } finally {
                                    isSending = false
                                }
                            }
                        }
                    }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.Send,
                            contentDescription = "ارسال",
                            tint = if (session != null && draft.isNotBlank()) Color(0xFF10202B) else NexaMuted,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }
    }
    actionInfo?.let { (title, message) ->
        AlertDialog(
            onDismissRequest = { actionInfo = null },
            containerColor = NexaPanel,
            title = { Text(title, color = NexaText) },
            text = { Text(message, color = NexaMuted) },
            confirmButton = { TextButton(onClick = { actionInfo = null }) { Text("متوجه شدم", color = NexaBlue) } }
        )
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (message.mine) Alignment.CenterStart else Alignment.CenterEnd
    ) {
        Surface(
            color = if (message.mine) Color(0xFF263D59) else Color(0xFF282B34),
            shape = if (message.mine) RoundedCornerShape(20.dp, 5.dp, 20.dp, 20.dp) else RoundedCornerShape(5.dp, 20.dp, 20.dp, 20.dp),
            modifier = Modifier.fillMaxWidth(0.82f)
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), horizontalAlignment = Alignment.End) {
                Text(message.text, color = NexaText, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(message.time, color = NexaMuted, fontSize = 10.sp)
                    if (message.mine) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Filled.Check, contentDescription = "ارسال‌شده", tint = NexaBlue, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AddContactDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NexaPanel,
        title = { Text("افزودن مخاطب", color = NexaText, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("نام مخاطب") },
                shape = RoundedCornerShape(16.dp)
            )
        },
        confirmButton = {
            TextButton(onClick = { onAdd(name) }, enabled = name.isNotBlank()) { Text("افزودن", color = NexaBlue) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف", color = NexaMuted) }
        },
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
    )
}
