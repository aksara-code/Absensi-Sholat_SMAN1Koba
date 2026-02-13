package com.example.absensisholatsman1koba

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Size
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
// IMPORT GRAFIS (Solusi Gambar 2)
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
// -------------------------
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner // Solusi Gambar 1
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.*
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors
// ... import yang dibutuhkan
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.BufferedReader
import java.io.InputStreamReader
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.core.*
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.automirrored.filled.ExitToApp // Untuk icon logout
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation

// ==========================================
// 1. DATA LAYER (ROOM DATABASE) - Tidak Berubah
// ==========================================

@Entity(tableName = "student_table", primaryKeys = ["nisn", "date"])
data class StudentEntity(
    val nisn: String,        // Kolom A (NISN) -> Dianggap sebagai QR Code
    val name: String,        // Kolom B (Nama)
    val gender: String,      // Kolom C (JK)
    val className: String,   // Kolom D (Kelas)
    val date: String,        // Tanggal Absensi (Diisi otomatis oleh aplikasi)
    val isPresent: Boolean = false
)

@Dao
interface StudentDao {
    @Query("SELECT * FROM student_table WHERE date = :date ORDER BY className ASC, name ASC") // Urutkan by Kelas lalu Nama
    fun getStudentsByDate(date: String): Flow<List<StudentEntity>>
    @Query("SELECT * FROM student_table WHERE nisn = :nisn LIMIT 1")
    suspend fun getStudentByNisn(nisn: String): StudentEntity?
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(student: StudentEntity)

    // Ubah parameter jadi nisn
    @Query("UPDATE student_table SET isPresent = 1 WHERE nisn = :nisn AND date = :date")
    suspend fun markPresent(nisn: String, date: String): Int
}

@Database(entities = [StudentEntity::class], version = 2, exportSchema = false) // Version naik jadi 2
abstract class AppDatabase : RoomDatabase() {
    abstract fun studentDao(): StudentDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "absensi_sekolah_db" // Ganti nama DB biar fresh
                )
                    .fallbackToDestructiveMigration() // Reset DB jika struktur berubah
                    .addCallback(StudentDatabaseCallback(context))
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }

    private class StudentDatabaseCallback(private val context: Context) : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            CoroutineScope(Dispatchers.IO).launch {
                populateDatabaseFromCSV(context)
            }
        }

        suspend fun populateDatabaseFromCSV(context: Context) {
            val dao = getDatabase(context).studentDao()
            val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

            try {
                val inputStream = context.assets.open("data_siswa.csv")
                val reader = BufferedReader(InputStreamReader(inputStream))

                var line: String? = reader.readLine()
                while (line != null) {
                    // Cek pemisah: Excel Indonesia biasanya pakai titik koma (;), US pakai koma (,)
                    // Kode di bawah mengantisipasi keduanya
                    val tokens = if (line.contains(";")) line.split(";") else line.split(",")

                    // Pastikan baris memiliki minimal 4 data (NISN, Nama, JK, Kelas)
                    if (tokens.size >= 4) {
                        val dataNisn = tokens[0].trim()   // Kolom A: NISN
                        val dataNama = tokens[1].trim()   // Kolom B: Nama
                        val dataJk = tokens[2].trim()     // Kolom C: JK
                        val dataKelas = tokens[3].trim()  // Kolom D: Kelas

                        // Kolom E (Tempat) & F (Tgl Lahir) tidak kita masukkan ke absensi
                        // agar aplikasi lebih ringan, tapi kalau mau bisa ditambah di Entity.

                        val student = StudentEntity(
                            nisn = dataNisn,
                            name = dataNama,
                            gender = dataJk,
                            className = dataKelas,
                            date = todayDate,
                            isPresent = false
                        )
                        dao.insert(student)
                    }
                    line = reader.readLine()
                }
                reader.close()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}

// ==========================================
// 2. VIEWMODEL - Tidak Berubah
// ==========================================

class AttendanceViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).studentDao()
    private val todayDate: String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    val students: Flow<List<StudentEntity>> = dao.getStudentsByDate(todayDate)
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    var scannedStudent by mutableStateOf<StudentEntity?>(null)
    var isError by mutableStateOf(false) // Untuk handle jika NISN tidak ditemukan

    fun processQrCode(nisn: String) {
        viewModelScope.launch {
            // 1. Cari data siswa dulu
            val student = dao.getStudentByNisn(nisn)

            if (student != null) {
                // 2. Jika ketemu, tandai hadir
                dao.markPresent(nisn, todayDate)

                // 3. Simpan data siswa ke state untuk ditampilkan di Popup Besar
                isError = false
                scannedStudent = student

                // 4. Hilangkan popup otomatis setelah 3 detik
                delay(3000)
                scannedStudent = null
            } else {
                // Jika NISN tidak ada di database
                isError = true
                delay(2000)
                isError = false
            }
        }
    }

    fun getFormattedDate(): String {
        return SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("id", "ID")).format(Date())
    }
}

class QrCodeAnalyzer(private val onQrCodeScanned: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val scanner = BarcodeScanning.getClient()
    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage != null) {
            val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
            scanner.process(image)
                .addOnSuccessListener { barcodes ->
                    for (barcode in barcodes) barcode.rawValue?.let { onQrCodeScanned(it) }
                }
                .addOnCompleteListener { imageProxy.close() }
        } else {
            imageProxy.close()
        }
    }
}

// ==========================================
// 3. UI MODERN (COMPOSE)
// ==========================================

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF006C4C), // Hijau Islami
                    onPrimary = Color.White,
                    secondary = Color(0xFF4C6358),
                    tertiary = Color(0xFF3E6373),
                    background = Color(0xFFFBFDF9),
                    surface = Color(0xFFFBFDF9)
                )
            ) {
                var currentScreen by remember { mutableStateOf("SCAN") }

                // State untuk Dialog Login
                var showLoginDialog by remember { mutableStateOf(false) }
                Surface(color = MaterialTheme.colorScheme.background) {
                    when (currentScreen) {
                        "SCAN" -> {
                            // Tampilkan Halaman Scan
                            ScanScreenWrapper(
                                viewModel = viewModel(),
                                onAdminClick = {
                                    showLoginDialog = true
                                } // Klik tombol admin -> Muncul Login
                            )
                        }

                        "DASHBOARD" -> {
                            // Tampilkan Dashboard Admin
                            AdminDashboard(
                                viewModel = viewModel(),
                                onLogout = {
                                    currentScreen = "SCAN"
                                } // Klik logout -> Kembali ke Scan
                            )
                        }
                    }
                    if (showLoginDialog) {
                        LoginDialog(
                            onDismiss = { showLoginDialog = false },
                            onLoginSuccess = {
                                showLoginDialog = false
                                currentScreen = "DASHBOARD" // Pindah ke Dashboard
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboard(viewModel: AttendanceViewModel, onLogout: () -> Unit) {
    // 1. DATA MASTER
    val students by viewModel.students.collectAsState(initial = emptyList())
    // Hanya ambil yang HADIR
    val presentStudents = students.filter { it.isPresent }

    // 2. STATE UNTUK FILTER & SEARCH
    var searchText by remember { mutableStateOf("") }
    var selectedClass by remember { mutableStateOf<String?>(null) }

    // 3. STATE UNTUK PAGINATION
    var currentPage by remember { mutableIntStateOf(1) }
    val itemsPerPage = 10 // Jumlah siswa per halaman

    // 4. LOGIKA FILTERING (Gabungan Search + Class)
    val filteredStudents = remember(presentStudents, searchText, selectedClass) {
        presentStudents.filter { student ->
            val matchesSearch = student.name.contains(searchText, ignoreCase = true) ||
                    student.nisn.contains(searchText)
            val matchesClass = selectedClass == null || student.className == selectedClass
            matchesSearch && matchesClass
        }
    }

    // 5. LOGIKA PAGINATION
    val totalItems = filteredStudents.size
    val totalPages = (totalItems + itemsPerPage - 1) / itemsPerPage
    // Hitung index potong data
    val startIndex = (currentPage - 1) * itemsPerPage
    val endIndex = minOf(startIndex + itemsPerPage, totalItems)
    val displayedStudents = if (startIndex < totalItems) {
        filteredStudents.subList(startIndex, endIndex)
    } else emptyList()

    // Reset halaman ke 1 jika filter berubah
    LaunchedEffect(searchText, selectedClass) { currentPage = 1 }

    // State Kamera & Permission
    var showCamera by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        if (isGranted) showCamera = true else Toast.makeText(context, "Izin kamera ditolak", Toast.LENGTH_SHORT).show()
    }

    // Ambil daftar kelas unik untuk Filter Chip
    val classList = remember(students) { students.map { it.className }.distinct().sorted() }

    // State UI Lainnya
    val scannedStudent = viewModel.scannedStudent
    val isError = viewModel.isError

    Scaffold(
        containerColor = Color(0xFFF5F7FA) // Background abu sangat muda
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {

            if (showCamera) {
                // --- TAMPILAN KAMERA (Kode Sama Seperti Sebelumnya) ---
                CameraView(
                    onCodeScanned = { nisn -> viewModel.processQrCode(nisn) },
                    onClose = { showCamera = false }
                )

                // POPUP NOTIFIKASI SUKSES (Kode Sama Seperti Sebelumnya)
                AnimatedVisibility(
                    visible = scannedStudent != null,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    scannedStudent?.let { student ->
                        SuccessPopup(student) // Refactor ke fungsi kecil di bawah
                    }
                }

                // Notifikasi Error
                AnimatedVisibility(visible = isError, modifier = Modifier.align(Alignment.Center)) {
                    ErrorPopup() // Refactor ke fungsi kecil di bawah
                }

            } else {
                // --- TAMPILAN DASHBOARD DATA ---
                Column(modifier = Modifier.fillMaxSize()) {

                    // A. HEADER & LOGO
                    HeaderSection(viewModel.getFormattedDate())
                    // B. STATISTIK CARD
                    StatistikCardSimple(
                        total = students.size,
                        hadir = presentStudents.size,
                        modifier = Modifier.padding(horizontal = 16.dp).padding(top = 16.dp)
                    )
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, "Logout", tint = Color.Black)
                    }
                    // C. SEARCH & FILTER SECTION
                    Column(modifier = Modifier.padding(16.dp)) {
                        // Search Bar
                        OutlinedTextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            placeholder = { Text("Cari Nama / NISN...") },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            )
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Filter Kelas (Horizontal Scroll)
                        Text("Filter Kelas:", style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            // Chip "Semua"
                            FilterChip(
                                selected = selectedClass == null,
                                onClick = { selectedClass = null },
                                label = { Text("Semua") },
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            // Chip Kelas-Kelas
                            classList.forEach { className ->
                                FilterChip(
                                    selected = selectedClass == className,
                                    onClick = { selectedClass = if (selectedClass == className) null else className },
                                    label = { Text(className) },
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                        }
                    }

                    // D. LIST SISWA (Pagination Result)
                    Box(modifier = Modifier.weight(1f)) {
                        if (displayedStudents.isEmpty()) {
                            EmptyStateView(
                                message = if (searchText.isNotEmpty()) "Data tidak ditemukan" else "Belum ada siswa hadir"
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(displayedStudents, key = { it.nisn }) { student ->
                                    StudentRowItem(student)
                                }
                            }
                        }
                    }

                    // E. PAGINATION CONTROLS (Footer)
                    if (totalPages > 1) {
                        Surface(
                            shadowElevation = 8.dp,
                            color = Color.White
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { if (currentPage > 1) currentPage-- },
                                    enabled = currentPage > 1,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                                ) { Text("<") }

                                Text(
                                    "Halaman $currentPage dari $totalPages",
                                    fontWeight = FontWeight.Bold
                                )

                                Button(
                                    onClick = { if (currentPage < totalPages) currentPage++ },
                                    enabled = currentPage < totalPages,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                                ) { Text(">") }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// KOMPONEN UI PENDUKUNG (LANGSUNG COPY KE BAWAH)
// ==========================================

@Composable
fun HeaderSection(date: String) {
    Surface(
        color = MaterialTheme.colorScheme.primary,
        shape = RoundedCornerShape(bottomEnd = 24.dp, bottomStart = 24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // LOGO
            Surface(
                shape = CircleShape,
                color = Color.White,
                modifier = Modifier.size(50.dp)
            ) {
                // Pastikan ada file logo di drawable
                Image(
                    painter = painterResource(id = R.drawable.logo),
                    contentDescription = null,
                    modifier = Modifier.padding(8.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column {
                Text(
                    text = "Absensi Sekolah",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = date,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
fun StatistikCardSimple(total: Int, hadir: Int, modifier: Modifier = Modifier) {
    val persentase = if (total > 0) (hadir.toFloat() / total.toFloat()) * 100 else 0f

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                progress = { persentase / 100f },
                modifier = Modifier.size(50.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text("Kehadiran Hari Ini", style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$hadir", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("/$total Siswa", style = MaterialTheme.typography.bodyMedium, color = Color.Gray, modifier = Modifier.padding(bottom = 4.dp, start = 4.dp))
                }
            }
        }
    }
}

@Composable
fun StudentRowItem(student: StudentEntity) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(1.dp),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Initial Avatar
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = student.name.take(1),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(student.name, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    text = "${student.className} | ${student.nisn}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
            }

            // Jam scan (Opsional: bisa ambil dari DB jika disimpan)
            Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF2E7D32), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun SuccessPopup(student: StudentEntity) {
    Card(
        modifier = Modifier.padding(32.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(10.dp),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF2E7D32), modifier = Modifier.size(80.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Text("BERHASIL!", fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
            Text(student.name, style = MaterialTheme.typography.headlineSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text("${student.className} - ${student.nisn}", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
        }
    }
}

@Composable
fun ErrorPopup() {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)), modifier = Modifier.padding(32.dp)) {
        Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Close, null, tint = Color.Red, modifier = Modifier.size(64.dp))
            Text("NISN TIDAK DIKENALI", fontWeight = FontWeight.Bold, color = Color.Red)
        }
    }
}
@Composable
fun EmptyStateView(message: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Outlined.PersonOff,
            contentDescription = null,
            modifier = Modifier.size(80.dp),
            tint = Color.LightGray
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            "Belum ada siswa yang hadir",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.Gray
        )
        Text(
            "Silakan scan QR Code",
            style = MaterialTheme.typography.bodySmall,
            color = Color.LightGray
        )
    }
}

@Composable
fun CameraView(onCodeScanned: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var lastScannedTime by remember { mutableLongStateOf(0L) }

    // State untuk Dialog Input Manual
    var showManualInput by remember { mutableStateOf(false) }
    var manualNisn by remember { mutableStateOf("") }

    // Suara Beep
    val toneGenerator = remember { ToneGenerator(AudioManager.STREAM_MUSIC, 100) }

    // Animasi Laser
    val infiniteTransition = rememberInfiniteTransition(label = "laser")
    val laserPosition by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "laserPos"
    )

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // 1. KAMERA PREVIEW
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build()
                    preview.setSurfaceProvider(previewView.surfaceProvider)

                    val imageAnalyzer = ImageAnalysis.Builder()
                        .setTargetResolution(Size(1280, 720))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    imageAnalyzer.setAnalyzer(Executors.newSingleThreadExecutor(), QrCodeAnalyzer { code ->
                        val currentTime = System.currentTimeMillis()
                        if (currentTime - lastScannedTime > 2000) {
                            lastScannedTime = currentTime
                            toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
                            onCodeScanned(code)
                        }
                    })

                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_FRONT_CAMERA, // Kamera Depan
                            preview,
                            imageAnalyzer
                        )
                    } catch (e: Exception) { e.printStackTrace() }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. OVERLAY SCANNER (Canvas)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scanSize = 280.dp.toPx()
            val left = (size.width - scanSize) / 2
            val top = (size.height - scanSize) / 2
            val right = left + scanSize
            val bottom = top + scanSize
            val cornerRadius = 24.dp.toPx()

            // Gelapkan area luar
            drawPath(
                path = Path().apply {
                    addRect(Rect(0f, 0f, size.width, size.height))
                    addRoundRect(RoundRect(left, top, right, bottom, CornerRadius(cornerRadius)))
                    fillType = PathFillType.EvenOdd
                },
                color = Color.Black.copy(alpha = 0.7f)
            )

            // Bingkai Putih
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(left, top),
                size = androidx.compose.ui.geometry.Size(scanSize, scanSize),
                cornerRadius = CornerRadius(cornerRadius),
                style = Stroke(width = 4.dp.toPx())
            )

            // Laser Merah
            val laserY = top + (scanSize * laserPosition)
            drawLine(
                color = Color.Red,
                start = Offset(left + 20f, laserY),
                end = Offset(right - 20f, laserY),
                strokeWidth = 4.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        }

        // 3. LOGO & TOMBOL CLOSE (Bagian Atas)
        Column(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Pastikan file 'logo' ada di drawable, atau ganti icon default
            Icon(
                painter = painterResource(id = R.drawable.logo),
                contentDescription = "Logo",
                tint = Color.Unspecified,
                modifier = Modifier.size(80.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text("Absensi Digital", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }

        // 4. BAGIAN BAWAH (Instruksi & Tombol Manual)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 50.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Arahkan kartu ke dalam kotak",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            // TOMBOL INPUT MANUAL BARU
            Button(
                onClick = { showManualInput = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White.copy(alpha = 0.2f),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(50)
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Input NISN Manual")
            }
        }
    }

    // 5. DIALOG POPUP INPUT MANUAL
    if (showManualInput) {
        AlertDialog(
            onDismissRequest = { showManualInput = false },
            title = { Text("Input Manual") },
            text = {
                Column {
                    Text("Masukkan Nomor Induk Siswa (NISN):", fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = manualNisn,
                        onValueChange = {
                            // Hanya izinkan angka
                            if (it.all { char -> char.isDigit() }) manualNisn = it
                        },
                        label = { Text("NISN") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (manualNisn.isNotEmpty()) {
                            onCodeScanned(manualNisn) // Proses absen
                            toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
                            showManualInput = false // Tutup dialog
                            manualNisn = "" // Reset input
                        }
                    }
                ) {
                    Text("Absen Sekarang")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualInput = false }) {
                    Text("Batal")
                }
            },
            containerColor = Color.White,
            titleContentColor = Color.Black,
            textContentColor = Color.Black
        )
    }
}
@Composable
fun LoginDialog(onDismiss: () -> Unit, onLoginSuccess: () -> Unit) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    // VISIBILITY PASSWORD
    var passwordVisible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Login Admin")
            }
        },
        text = {
            Column {
                Text("Masukkan akses khusus admin.", fontSize = 14.sp, color = Color.Gray)
                Spacer(modifier = Modifier.height(16.dp))

                // Input Username
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; isError = false },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Input Password
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; isError = false },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        val image = if (passwordVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(image, null)
                        }
                    },
                    isError = isError,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isError) {
                    Text(
                        text = "Username atau Password salah!",
                        color = Color.Red,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    // VERIFIKASI LOGIN DISINI
                    if (username == "sman1koba" && password == "koba123") {
                        onLoginSuccess()
                    } else {
                        isError = true
                    }
                }
            ) {
                Text("Masuk")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
@Composable
fun ScanScreenWrapper(
    viewModel: AttendanceViewModel,
    onAdminClick: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Panggil Kamera Full Screen
        // (Pastikan fungsi CameraView Anda yang sebelumnya sudah ada di file ini)
        CameraView(
            onCodeScanned = { nisn -> viewModel.processQrCode(nisn) },
            onClose = { /* Tidak perlu fungsi close karena ini halaman utama */ }
        )

        // 2. Tampilkan Popup Sukses/Gagal (Copy dari kode sebelumnya)
        val scannedStudent = viewModel.scannedStudent
        val isError = viewModel.isError

        AnimatedVisibility(
            visible = scannedStudent != null,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            scannedStudent?.let { SuccessPopup(it) }
        }

        AnimatedVisibility(visible = isError, modifier = Modifier.align(Alignment.Center)) {
            ErrorPopup()
        }

        // 3. TOMBOL LOGIN ADMIN (Pojok Kanan Atas)
        // Kita gunakan ikon Kunci/Gembok agar tidak mencolok bagi siswa
        IconButton(
            onClick = onAdminClick,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 48.dp, end = 24.dp) // Padding disesuaikan biar gak ketutupan status bar
                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                .size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AdminPanelSettings, // Atau Icons.Default.Lock
                contentDescription = "Login Admin",
                tint = Color.White
            )
        }
    }
}