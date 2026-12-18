package com.fpi.app.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.fpi.app.AppContainer
import com.fpi.app.data.Codec
import com.fpi.app.data.ageAt
import com.fpi.app.data.db.ProfileEntity
import com.fpi.app.ui.Routes
import com.fpi.app.ui.components.*
import com.fpi.app.ui.fpiViewModel
import com.fpi.app.ui.theme.FpiColors
import com.fpi.engine.model.Foot
import com.fpi.engine.model.Level
import com.fpi.engine.model.Position
import com.fpi.engine.nutrition.Sex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

// ---------------------------------------------------------------- Splash

@Composable
fun SplashScreen(container: AppContainer, nav: NavHostController) {
    val scale = remember { Animatable(0.6f) }
    val alpha = remember { Animatable(0f) }
    val inf = rememberInfiniteTransition(label = "pulse")
    val ring by inf.animateFloat(0.9f, 1.15f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "ring")
    LaunchedEffect(Unit) {
        launch { scale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 180f)) }
        alpha.animateTo(1f, tween(700))
        delay(1100)
        val settings = container.settings.settings.first()
        val profile = container.repo.getProfile()
        val dest = if (settings.onboarded && profile != null) Routes.HOME else Routes.WELCOME
        nav.navigate(dest) { popUpTo(Routes.SPLASH) { inclusive = true } }
    }
    Box(Modifier.fillMaxSize().background(FpiColors.HeroGradient), contentAlignment = Alignment.Center) {
        Box(Modifier.size(220.dp).scale(ring).clip(CircleShape).background(FpiColors.Grass.copy(alpha = 0.10f)))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.scale(scale.value)) { FpiLogo(size = 112.dp) }
            Spacer(Modifier.height(24.dp))
            Column(Modifier.alpha(alpha.value), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("FOOTBALL PERFORMANCE", color = Color.White, style = MaterialTheme.typography.titleMedium, letterSpacing = 3.sp, fontWeight = FontWeight.Black)
                Text("INTELLIGENCE", color = FpiColors.Light, style = MaterialTheme.typography.titleMedium, letterSpacing = 6.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(18.dp))
                Text("SIMULER · ANALYSER · COMPRENDRE · PROGRESSER", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

// ---------------------------------------------------------------- Connexion / Bienvenue

@Composable
fun WelcomeScreen(container: AppContainer, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    var accepted by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(FpiColors.HeroGradient).systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Spacer(Modifier.height(32.dp))
        FpiLogo(size = 72.dp)
        Spacer(Modifier.height(24.dp))
        Text("Ton laboratoire personnel d'intelligence footballistique.", color = Color.White, style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(12.dp))
        Text("Simule tes performances, comprends tes lacunes, reçois un programme adapté et construis ton passeport sportif.",
            color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(28.dp))
        listOf(
            Icons.Default.Science to "100 % simulation : aucune géolocalisation, caméra ni capteur.",
            Icons.Default.Insights to "Notes et indices calculés par des formules transparentes.",
            Icons.Default.Lock to "Tes données restent sur ton téléphone. Tu en es propriétaire.",
        ).forEach { (icon, txt) ->
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = FpiColors.Light, modifier = Modifier.size(18.dp)) }
                Spacer(Modifier.width(12.dp))
                Text(txt, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { accepted = !accepted }) {
            Checkbox(accepted, { accepted = it }, colors = CheckboxDefaults.colors(checkedColor = FpiColors.Grass, uncheckedColor = Color.White))
            Text("J'accepte que FPI enregistre localement mes données (profil, statistiques, allergies, récupération) pour calculer mes analyses. Je peux les exporter ou les supprimer à tout moment.",
                color = Color.White, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { scope.launch { container.settings.setPrivacyAccepted(true); nav.navigate(Routes.ONBOARDING) } },
            enabled = accepted, modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = FpiColors.Grass, contentColor = Color.White),
        ) { Text("Créer mon profil joueur", style = MaterialTheme.typography.titleMedium) }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Text("Compte FPI Cloud — non encore développé", color = Color.White.copy(alpha = 0.6f))
        }
        Text("La synchronisation multi-appareils sera proposée dans une version ultérieure. La version 1 fonctionne entièrement hors connexion avec un profil local.",
            color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
    }
}

// ---------------------------------------------------------------- Profil (création / modification)

class ProfileEditViewModel(private val c: AppContainer) : ViewModel() {
    var form by mutableStateOf<ProfileEntity?>(null); private set
    var saving by mutableStateOf(false); private set

    init {
        viewModelScope.launch {
            form = c.repo.getProfile() ?: ProfileEntity(displayName = "", mainPosition = Position.CENTRAL_MID.name, createdAtEpochDay = LocalDate.now().toEpochDay())
        }
    }

    fun update(f: (ProfileEntity) -> ProfileEntity) { form = form?.let(f) }

    fun importPhoto(context: Context, uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        val dest = File(context.filesDir, "profile_photo.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val bytes = input.readBytes()
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            var sample = 1; while (opts.outWidth / sample > 800) sample *= 2
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@use
            dest.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
            withContext(Dispatchers.Main) { update { it.copy(photoPath = dest.absolutePath + "?v=" + System.currentTimeMillis()) } }
        }
    }

    fun save(onDone: () -> Unit) = viewModelScope.launch {
        val f = form ?: return@launch
        saving = true
        c.repo.saveProfile(f.copy(displayName = f.displayName.trim(), photoPath = f.photoPath?.substringBefore('?')))
        c.settings.setOnboarded(true)
        saving = false
        onDone()
    }
}

@Composable
fun ProfilePhoto(path: String?, size: Dp, initials: String = "") {
    val bmp = remember(path) { path?.substringBefore('?')?.let { p -> runCatching { BitmapFactory.decodeFile(p)?.asImageBitmap() }.getOrNull() } }
    Box(Modifier.size(size).clip(CircleShape).background(FpiColors.Light), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, "Photo de profil", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (initials.isNotBlank()) Text(initials.take(2).uppercase(), color = FpiColors.Deep, fontWeight = FontWeight.Black, fontSize = (size.value * 0.36f).sp)
        else Icon(Icons.Default.Person, null, tint = FpiColors.Deep, modifier = Modifier.size(size * 0.5f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditScreen(container: AppContainer, nav: NavHostController, onboarding: Boolean) {
    val vm = fpiViewModel { ProfileEditViewModel(container) }
    val f = vm.form ?: return
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.importPhoto(context, it) } }
    var showDate by remember { mutableStateOf(false) }
    val age = f.ageAt()
    val nameOk = f.displayName.isNotBlank()
    val heightOk = f.heightCm == null || f.heightCm in 120..230
    val weightOk = f.weightKg == null || f.weightKg in 30.0..150.0
    val birthOk = f.birthDateEpochDay != null && (age ?: 0) in 6..60
    val canSave = nameOk && heightOk && weightOk && birthOk && f.heightCm != null

    Scaffold(
        topBar = { FpiTopBar(if (onboarding) "Création du profil" else "Modifier le profil", onBack = { nav.popBackStack() }) },
        containerColor = FpiColors.Grey,
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FpiCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        ProfilePhoto(f.photoPath, 76.dp, f.displayName)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Photo de profil (facultative)", style = MaterialTheme.typography.titleSmall)
                        Row {
                            TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Choisir") }
                            if (f.photoPath != null) TextButton(onClick = { vm.update { it.copy(photoPath = null) } }) { Text("Retirer") }
                        }
                    }
                }
            }
            SectionTitle("Informations personnelles")
            FpiCard {
                OutlinedTextField(f.displayName, { v -> vm.update { it.copy(displayName = v.take(40)) } }, label = { Text("Nom et prénom ou pseudonyme *") },
                    isError = !nameOk, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { showDate = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Cake, null); Spacer(Modifier.width(8.dp))
                    Text(f.birthDateEpochDay?.let { "Né(e) le " + LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + " · $age ans" } ?: "Date de naissance *")
                }
                if (f.birthDateEpochDay != null && !birthOk) Text("L'âge doit être compris entre 6 et 60 ans.", color = FpiColors.Negative, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(f.heightCm?.toString() ?: "", { v -> vm.update { it.copy(heightCm = v.filter(Char::isDigit).take(3).toIntOrNull()) } },
                        label = { Text("Taille (cm) *") }, isError = !heightOk, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(f.weightKg?.let { com.fpi.engine.util.fmt(it) } ?: "", { v -> vm.update { it.copy(weightKg = v.replace(',', '.').filter { c -> c.isDigit() || c == '.' }.take(5).toDoubleOrNull()) } },
                        label = { Text("Poids (kg)") }, isError = !weightOk, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(f.club ?: "", { v -> vm.update { it.copy(club = v.take(40).ifBlank { null }) } }, label = { Text("Club (facultatif)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(f.country ?: "", { v -> vm.update { it.copy(country = v.take(30).ifBlank { null }) } }, label = { Text("Pays (facultatif)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text("Sexe (facultatif, uniquement pour l'estimation nutritionnelle)", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                ChoiceChips(Sex.entries, Codec.enumOr(f.sex, Sex.UNSPECIFIED), { it.label }) { s -> vm.update { it.copy(sex = s.name) } }
            }
            if (age != null && age < 16) InfoBanner("Joueur de moins de 16 ans : l'utilisation de FPI doit se faire avec l'accord d'un parent ou responsable légal. Les recommandations physiques et nutritionnelles sont adaptées et prudentes.", BannerKind.WARNING)
            SectionTitle("Informations footballistiques")
            FpiCard {
                Dropdown("Poste principal *", Position.entries, Codec.enumOr(f.mainPosition, Position.CENTRAL_MID), { it.label }, { p -> p?.let { pp -> vm.update { it.copy(mainPosition = pp.name) } } })
                Spacer(Modifier.height(8.dp))
                Dropdown("Poste secondaire", Position.entries, f.secondaryPosition?.let { Codec.enumOr(it, Position.CENTRAL_MID) }, { it.label }, { p -> vm.update { it.copy(secondaryPosition = p?.name) } }, allowNone = true)
                Spacer(Modifier.height(10.dp))
                Text("Pied dominant", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                ChoiceChips(Foot.entries, Codec.enumOr(f.foot, Foot.RIGHT), { it.label }) { v -> vm.update { it.copy(foot = v.name) } }
                Spacer(Modifier.height(6.dp))
                Text("Niveau de pratique", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
                ChoiceChips(Level.entries, Codec.enumOr(f.level, Level.AMATEUR), { it.label }) { v -> vm.update { it.copy(level = v.name) } }
                Spacer(Modifier.height(6.dp))
                Stepper("Années d'expérience", f.yearsExperience, { v -> vm.update { it.copy(yearsExperience = v) } }, max = 40)
                Stepper("Entraînements par semaine", f.trainingsPerWeek, { v -> vm.update { it.copy(trainingsPerWeek = (v ?: 0).coerceIn(0, 7)) } }, max = 7)
                Stepper("Matchs par semaine", f.matchesPerWeek, { v -> vm.update { it.copy(matchesPerWeek = (v ?: 0).coerceIn(0, 3)) } }, max = 3)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(f.objectives ?: "", { v -> vm.update { it.copy(objectives = v.take(300).ifBlank { null }) } },
                    label = { Text("Objectifs personnels") }, placeholder = { Text("Ex. : gagner en vitesse, devenir titulaire…") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Text("Tu pourras définir des objectifs chiffrés (ex. 80 % de passes réussies) dans « Objectifs ».", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted)
            }
            Button(onClick = { vm.save { if (onboarding) nav.navigate(Routes.HOME) { popUpTo(0) } else nav.popBackStack() } },
                enabled = canSave && !vm.saving, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (onboarding) "Terminer et découvrir FPI" else "Enregistrer")
            }
            if (!canSave) Text("Champs obligatoires : nom ou pseudonyme, date de naissance, taille, poste principal.", style = MaterialTheme.typography.bodySmall, color = FpiColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(24.dp))
        }
    }
    if (showDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (f.birthDateEpochDay ?: LocalDate.now().minusYears(18).toEpochDay()) * 86_400_000L,
            yearRange = (LocalDate.now().year - 60)..(LocalDate.now().year - 5),
        )
        DatePickerDialog(onDismissRequest = { showDate = false }, confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { ms -> vm.update { it.copy(birthDateEpochDay = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()) } }
                showDate = false
            }) { Text("Valider") }
        }, dismissButton = { TextButton(onClick = { showDate = false }) { Text("Annuler") } }) { DatePicker(state) }
    }
}
