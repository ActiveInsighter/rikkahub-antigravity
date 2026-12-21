package me.rerere.rikkahub.ui.pages.examdocs

import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import me.rerere.rikkahub.ui.components.nav.SmoothLargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Key01
import me.rerere.hugeicons.stroke.Refresh03
import me.rerere.hugeicons.stroke.UserCircle
import me.rerere.rikkahub.data.examdocs.DocsAccountRepository
import me.rerere.rikkahub.data.examdocs.DocsCloudError
import me.rerere.rikkahub.data.examdocs.DocsProgressRepository
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import org.koin.compose.koinInject
import java.text.DateFormat
import java.util.Date

@Composable
fun ExamDocsAccountPage() {
    val accounts = koinInject<DocsAccountRepository>()
    val repository = koinInject<DocsProgressRepository>()
    val account by accounts.state.collectAsStateWithLifecycle()
    val syncing by repository.syncing.collectAsStateWithLifecycle()
    val syncError by repository.syncError.collectAsStateWithLifecycle()
    val storageError by repository.storageError.collectAsStateWithLifecycle()
    val user = account.user
    val pending by remember(user?.id) { user?.let { repository.pending(it.id) } ?: flowOf(0) }
        .collectAsStateWithLifecycle(initialValue = 0)
    val position by remember(user?.id) { user?.let { repository.position(it.id) } ?: flowOf(null) }
        .collectAsStateWithLifecycle(initialValue = null)
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scope = rememberCoroutineScope()
    var email by rememberSaveable { mutableStateOf("") }
    var sentTo by rememberSaveable { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun perform(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        notice = null
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: DocsCloudError) {
                error = failure.message
            } catch (failure: IllegalStateException) {
                error = failure.message ?: "操作未完成"
            } catch (_: Exception) {
                error = "操作未完成，请检查网络或设备存储后重试"
            } finally {
                busy = false
            }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            SmoothLargeTopAppBar(
                title = { Text("Exam Docs 账号") },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        containerColor = CustomColors.topBarColors.containerColor,
    ) { insets ->
        val focusManager = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(insets)
                .imePadding(),
            contentPadding = insets + PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (account.restoring) item {
                Text("正在读取账号…", style = MaterialTheme.typography.bodyMedium)
            }

            if (user != null) item {
                val lastSynced = position?.syncedAt?.let {
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it))
                }
                val status = when {
                    account.needsLogin -> "登录已过期，待同步记录保存在本机"
                    syncing == user.id -> "正在同步…"
                    syncError?.first == user.id -> syncError?.second
                    pending > 0 -> "$pending 条记录等待联网同步"
                    lastSynced != null -> "上次同步 $lastSynced"
                    else -> "等待首次同步"
                }
                CardGroup {
                    item(
                        leadingContent = { CardGroupIcon(HugeIcons.UserCircle) },
                        headlineContent = { Text(user.email) },
                        supportingContent = { status?.let { Text(it) } },
                    )
                    if (!account.needsLogin) item(
                        onClick = if (syncing == user.id) null else { { repository.requestSync(user.id, force = true) } },
                        leadingContent = { CardGroupIcon(HugeIcons.Refresh03) },
                        headlineContent = { Text("立即同步") },
                    )
                    if (!account.needsLogin) item(
                        onClick = if (busy || syncing == user.id) null else { {
                            perform {
                                val count = repository.importGuest(user.id)
                                notice = if (count > 0) "已导入 $count 条本机记录" else "没有新的访客记录需要导入"
                            }
                        } },
                        headlineContent = { Text("导入未登录时的记录") },
                        supportingContent = { Text("只补充此账号尚未保存的记录") },
                    )
                    item(
                        onClick = if (busy) null else { {
                            perform {
                                accounts.signOut()
                                code = ""
                                sentTo = null
                            }
                        } },
                        headlineContent = { Text("退出登录") },
                        supportingContent = { Text("此账号的记录仍保存在本机") },
                    )
                }
            }

            if (!account.restoring && (user == null || account.needsLogin)) item {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = CustomColors.listItemColors.containerColor,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = if (accounts.configured) "用网页端同一个邮箱登录，继续同步答题记录。"
                            else "此安装包未配置 Exam Docs 云端账号，作答可保存在本机。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (accounts.configured) {
                            val address = sentTo
                            if (address == null) {
                                val sendOtpAction = {
                                    focusManager.clearFocus(force = true)
                                    keyboard?.hide()
                                    val target = email.trim()
                                    if (!busy && Patterns.EMAIL_ADDRESS.matcher(target).matches()) {
                                        perform {
                                            accounts.sendOtp(target)
                                            sentTo = target
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = email,
                                    onValueChange = { email = it },
                                    label = { Text("邮箱") },
                                    placeholder = { Text("name@example.com") },
                                    leadingIcon = { Icon(HugeIcons.UserCircle, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                    singleLine = true,
                                    enabled = !busy,
                                    shape = RoundedCornerShape(16.dp),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Done,
                                        autoCorrectEnabled = false,
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { sendOtpAction() }),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Button(
                                    enabled = !busy && Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches(),
                                    onClick = { sendOtpAction() },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                                ) {
                                    Text("发送验证码", fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                val verifyAction = {
                                    focusManager.clearFocus(force = true)
                                    keyboard?.hide()
                                    if (!busy && code.length >= 6) {
                                        perform {
                                            accounts.verifyOtp(address, code)
                                            code = ""
                                            sentTo = null
                                        }
                                    }
                                }
                                Text(
                                    text = "验证码已发送至 $address",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedTextField(
                                    value = code,
                                    onValueChange = { code = it.filter { char -> char in '0'..'9' }.take(10) },
                                    label = { Text("邮箱验证码") },
                                    leadingIcon = { Icon(HugeIcons.Key01, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                    singleLine = true,
                                    enabled = !busy,
                                    shape = RoundedCornerShape(16.dp),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Done,
                                        autoCorrectEnabled = false,
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { verifyAction() }),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Button(
                                    onClick = { verifyAction() },
                                    enabled = !busy && code.length >= 6,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                                ) {
                                    Text("登录", fontWeight = FontWeight.SemiBold)
                                }
                                TextButton(
                                    onClick = { sentTo = null; code = ""; error = null },
                                    enabled = !busy,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("更换邮箱或重新发送")
                                }
                            }
                        }
                    }
                }
            }

            notice?.let { message ->
                item { Text(message, style = MaterialTheme.typography.bodyMedium) }
            }
            val message = error ?: storageError
            if (message != null) item {
                Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
