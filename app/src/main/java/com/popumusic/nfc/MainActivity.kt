package com.popumusic.nfc

import android.app.PendingIntent
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.popumusic.nfc.ui.theme.NFCTheme

class MainActivity : ComponentActivity() {
    companion object {
        private const val TAG = "NFC读卡器"
    }

    private var nfcAdapter: NfcAdapter? = null
    private var pendingIntent: PendingIntent? = null
    private var intentFiltersArray: Array<IntentFilter>? = null
    private var techListsArray: Array<Array<String>>? = null

    private var tagInfo by mutableStateOf<NFCReader.NFCTagInfo?>(null)
    private var isNfcSupported by mutableStateOf(true)
    private var isNfcEnabled by mutableStateOf(false)
    private var scanningStatus by mutableStateOf("等待NFC标签...")
    private var showErrorDialog by mutableStateOf(false)
    private var errorMessage by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        Log.d(TAG, "onCreate: 初始化MainActivity")

        // Initialize NFC adapter
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)

        if (nfcAdapter == null) {
            Log.w(TAG, "NFC不支持: 此设备没有NFC适配器")
            isNfcSupported = false
            scanningStatus = "此设备不支持NFC功能"
        } else {
            isNfcEnabled = nfcAdapter?.isEnabled == true
            Log.d(TAG, "NFC适配器状态: ${if (isNfcEnabled) "已启用" else "已禁用"}")
            if (!isNfcEnabled) {
                scanningStatus = "NFC已禁用，请在设置中启用"
            }
        }

        // Setup NFC intent
        val intent = Intent(this, javaClass).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_MUTABLE
        )

        // Setup intent filters
        val ndefFilter = IntentFilter(NfcAdapter.ACTION_NDEF_DISCOVERED).apply {
            try {
                addDataType("*/*")
            } catch (e: IntentFilter.MalformedMimeTypeException) {
                throw RuntimeException("Failed to add MIME type.", e)
            }
        }

        intentFiltersArray = arrayOf(
            ndefFilter,
            IntentFilter(NfcAdapter.ACTION_TAG_DISCOVERED),
            IntentFilter(NfcAdapter.ACTION_TECH_DISCOVERED)
        )

        // Setup tech lists
        techListsArray = arrayOf(
            arrayOf(
                "android.nfc.tech.IsoDep",
                "android.nfc.tech.NfcA",
                "android.nfc.tech.NfcB",
                "android.nfc.tech.NfcF",
                "android.nfc.tech.NfcV",
                "android.nfc.tech.Ndef",
                "android.nfc.tech.NdefFormatable",
                "android.nfc.tech.MifareClassic",
                "android.nfc.tech.MifareUltralight"
            )
        )

        setContent {
            NFCTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    NFCReaderScreen(
                        tagInfo = tagInfo,
                        isNfcSupported = isNfcSupported,
                        isNfcEnabled = isNfcEnabled,
                        scanningStatus = scanningStatus,
                        onClearData = {
                            tagInfo = null
                            scanningStatus = "等待NFC标签..."
                        }
                    )

                    // 错误对话框
                    if (showErrorDialog) {
                        AlertDialog(
                            onDismissRequest = { showErrorDialog = false },
                            title = { Text("NFC读取错误") },
                            text = { Text(errorMessage) },
                            confirmButton = {
                                TextButton(onClick = { showErrorDialog = false }) {
                                    Text("确定")
                                }
                            }
                        )
                    }
                }
            }
        }

        // Handle intent if app was opened via NFC
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG, "onResume: Activity恢复")

        isNfcEnabled = nfcAdapter?.isEnabled == true
        Log.d(TAG, "当前NFC状态: ${if (isNfcEnabled) "已启用" else "已禁用"}")

        if (isNfcSupported && isNfcEnabled) {
            Log.d(TAG, "启用NFC前台调度")
            nfcAdapter?.enableForegroundDispatch(
                this,
                pendingIntent,
                intentFiltersArray,
                techListsArray
            )
            if (tagInfo == null) {
                scanningStatus = "准备扫描，请将NFC标签靠近设备..."
            }
        }
    }

    override fun onPause() {
        super.onPause()
        Log.d(TAG, "onPause: Activity暂停")
        nfcAdapter?.disableForegroundDispatch(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Log.d(TAG, "onNewIntent: 收到新的Intent")
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        val action = intent.action
        Log.d(TAG, "handleIntent: action = $action")

        if (NfcAdapter.ACTION_NDEF_DISCOVERED == action ||
            NfcAdapter.ACTION_TAG_DISCOVERED == action ||
            NfcAdapter.ACTION_TECH_DISCOVERED == action) {

            Log.d(TAG, "检测到NFC标签Intent")

            val tag: Tag? = intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
            if (tag != null) {
                Log.d(TAG, "标签对象不为空，开始读取")
                scanningStatus = "检测到标签！正在读取数据..."
                try {
                    tagInfo = NFCReader.readTag(tag)
                    scanningStatus = "标签读取成功！"
                    Log.i(TAG, "标签读取成功！")
                    Toast.makeText(this, "NFC标签已扫描！", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    scanningStatus = "读取标签时出错：${e.message}"
                    Log.e(TAG, "读取标签时出错", e)
                    errorMessage = "读取NFC标签失败\n\n错误信息：${e.message ?: "未知错误"}"
                    showErrorDialog = true
                }
            } else {
                Log.w(TAG, "标签对象为空")
                errorMessage = "NFC标签无效\n\n未能获取到标签数据"
                showErrorDialog = true
            }
        } else {
            Log.d(TAG, "非NFC标签Intent，忽略")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NFCReaderScreen(
    tagInfo: NFCReader.NFCTagInfo?,
    isNfcSupported: Boolean,
    isNfcEnabled: Boolean,
    scanningStatus: String,
    onClearData: () -> Unit
) {
    Scaffold { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Status Card
            StatusCard(
                isNfcSupported = isNfcSupported,
                isNfcEnabled = isNfcEnabled,
                scanningStatus = scanningStatus
            )

            // Clear button (only shown when there's data)
            AnimatedVisibility(visible = tagInfo != null) {
                Button(
                    onClick = onClearData,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("清除数据")
                }
            }

            // Tag Information
            if (tagInfo != null) {
                TagInfoCard(tagInfo)
            }
        }
    }
}

@Composable
fun StatusCard(
    isNfcSupported: Boolean,
    isNfcEnabled: Boolean,
    scanningStatus: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when {
                !isNfcSupported -> MaterialTheme.colorScheme.errorContainer
                !isNfcEnabled -> MaterialTheme.colorScheme.tertiaryContainer
                else -> MaterialTheme.colorScheme.primaryContainer
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(
                            color = when {
                                !isNfcSupported -> Color.Red
                                !isNfcEnabled -> Color(0xFFFF9800)
                                else -> Color(0xFF4CAF50)
                            },
                            shape = RoundedCornerShape(6.dp)
                        )
                )
                Text(
                    text = "NFC状态",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = when {
                    !isNfcSupported -> "不支持"
                    !isNfcEnabled -> "已禁用"
                    else -> "已启用"
                },
                style = MaterialTheme.typography.bodyLarge
            )

            Divider()

            Text(
                text = scanningStatus,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun TagInfoCard(tagInfo: NFCReader.NFCTagInfo) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 设备地址（自适应缩放）
            if (tagInfo.bleAddress != "未找到") {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    AutoSizeText(
                        text = tagInfo.bleAddress,
                        maxWidth = maxWidth,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            fontFamily = FontFamily.Monospace
                        )
                    )
                }

                // 二维码（使用随机颜色）
                val qrBitmap = remember(tagInfo.bleAddress, tagInfo.qrColor) {
                    QRCodeGenerator.generateQRCode(
                        content = tagInfo.bleAddress,
                        width = 400,
                        height = 400,
                        foregroundColor = tagInfo.qrColor
                    )
                }

                qrBitmap?.let { bitmap ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = Color.White
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "设备地址二维码",
                            modifier = Modifier
                                .size(300.dp)
                                .padding(16.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                }

                // 时间戳显示
                Text(
                    text = tagInfo.timestamp,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
fun InfoSection(
    title: String,
    content: String,
    isMonospace: Boolean = false
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Text(
                text = content,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp),
                fontFamily = if (isMonospace) FontFamily.Monospace else FontFamily.Default
            )
        }
    }
}

@Composable
fun AutoSizeText(
    text: String,
    maxWidth: Dp,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    // 计算最佳字体大小
    val fontSize = remember(text, maxWidth) {
        var currentSize = style.fontSize.value
        val maxWidthPx = with(density) { maxWidth.toPx() }

        // 从大到小尝试字体大小，直到文本适合宽度
        while (currentSize > 8f) {
            val measuredWidth = textMeasurer.measure(
                text = text,
                style = style.copy(fontSize = currentSize.sp)
            ).size.width

            if (measuredWidth <= maxWidthPx * 0.95f) { // 留5%边距
                break
            }
            currentSize -= 0.5f
        }
        currentSize.sp
    }

    Text(
        text = text,
        style = style.copy(fontSize = fontSize),
        maxLines = 1,
        softWrap = false,
        modifier = modifier
    )
}
