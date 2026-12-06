"""Apply MangaVoice Reader changes to the pinned Mihon source."""
from pathlib import Path
import shutil
root=Path("upstream")
def replace(path, old, new):
    p=root/path
    text=p.read_text()
    if old not in text: raise RuntimeError(f"Missing anchor: {path}: {old[:80]}")
    p.write_text(text.replace(old,new,1))
base="app/src/main/java/eu/kanade/tachiyomi/ui/reader/"
p=base+"ReaderActivity.kt"
replace(p,"class ReaderActivity : BaseActivity() {","// Modified by MangaVoice Reader.\nclass ReaderActivity : BaseActivity() {\n    private var mangaVoice: MangaVoiceController? = null")
replace(p,"        binding.setComposeOverlay()","        mangaVoice = MangaVoiceController(this)\n        binding.setComposeOverlay()")
replace(p,"    override fun onPause() {\n","    override fun onPause() {\n        mangaVoice?.stop()\n")
replace(p,"    override fun onDestroy() {\n","    override fun onDestroy() {\n        mangaVoice?.close()\n        mangaVoice = null\n")
replace(p,"        viewModel.onPageSelected(page)\n","        viewModel.onPageSelected(page)\n        mangaVoice?.selected(page)\n")
replace(p,"import androidx.compose.foundation.layout.navigationBarsPadding","import androidx.compose.foundation.layout.navigationBarsPadding\nimport androidx.compose.foundation.layout.statusBarsPadding\nimport androidx.compose.foundation.layout.padding\nimport androidx.compose.foundation.layout.Column\nimport androidx.compose.material3.Button\nimport androidx.compose.material3.TextButton\nimport androidx.compose.material3.Slider\nimport androidx.compose.material3.Switch\nimport androidx.compose.runtime.mutableStateOf\nimport androidx.compose.runtime.setValue")
replace(p,"            AppBars(state = state)\n",'''            AppBars(state = state)
            mangaVoice?.let { voice ->
                var settings by remember { mutableStateOf(false) }
                if (!state.menuVisible) {
                    Column(
                        modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Button(onClick = { voice.toggle() }) {
                                Text(if (voice.playing.value) "■ Stop" else "▶ Lire")
                            }
                            TextButton(onClick = { voice.stop(); settings = true }) { Text("Voix") }
                        }
                        if (voice.status.value.isNotBlank()) {
                            androidx.compose.material3.Surface { Text(voice.status.value, modifier = Modifier.padding(4.dp)) }
                        }
                    }
                }
                if (settings) {
                    AlertDialog(
                        onDismissRequest = { settings = false },
                        title = { Text("MangaVoice") },
                        text = {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Anglais (sinon français)", modifier = Modifier.weight(1f))
                                    Switch(checked = voice.english.value, onCheckedChange = { voice.english.value = it })
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Voix variées par dialogue", modifier = Modifier.weight(1f))
                                    Switch(checked = voice.varied.value, onCheckedChange = { voice.varied.value = it })
                                }
                                Text("Vitesse : " + String.format(java.util.Locale.FRANCE, "%.1f", voice.rate.value))
                                Slider(value = voice.rate.value, onValueChange = { voice.rate.value = it }, valueRange = 0.7f..1.6f)
                                Text("Reconnaissance locale. Les voix alternent entre bulles : les personnages ne sont pas identifiés automatiquement.")
                                if (voice.preview.value.isNotBlank()) {
                                    Text("Dernier texte détecté :")
                                    Text(voice.preview.value.take(350))
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { settings = false }) { Text("OK") } },
                    )
                }
            }
''')
shutil.copyfile("overlay/MangaVoiceController.kt",root/(base+"MangaVoiceController.kt"))
p="app/build.gradle.kts"
replace(p,'applicationId = "app.mihon"','applicationId = "com.mangavoice.reader"')
replace(p,"dependencies {\n    baselineProfile", 'dependencies {\n    implementation("com.google.mlkit:text-recognition:16.0.1")\n    baselineProfile')
replace(p,"import com.android.build.api.variant.ApplicationVariant","// Modified by MangaVoice Reader.\nimport com.android.build.api.variant.ApplicationVariant")
p="app/src/main/AndroidManifest.xml"
replace(p,'    <application\n','    <!-- Modified by MangaVoice Reader. -->\n    <queries><intent><action android:name="android.intent.action.TTS_SERVICE" /></intent></queries>\n    <application\n')
replace(p,'android:label="@string/app_name"','android:label="MangaVoice Reader"')
# Avoid reusing official branding in string resources and launchers.
for f in root.glob("i18n/src/commonMain/moko-resources/**/strings.xml"):
    s=f.read_text()
    import re
    changed=re.sub(r'(<string name="app_name">)[^<]*(</string>)',r'\1MangaVoice Reader\2',s)
    if changed!=s: f.write_text(changed.replace("<resources>", "<resources>\n    <!-- Modified by MangaVoice Reader. -->",1))
icon='<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108"><!-- Modified by MangaVoice Reader. --><path android:fillColor="#B8D9FF" android:pathData="M26,34 L49,38 L49,75 L26,71 Z M55,38 L78,34 L78,71 L55,75 Z"/><path android:fillColor="#305A9D" android:pathData="M40,44 L40,65 L58,54 Z"/></vector>'
for f in (root/"app/src/main/res/drawable").glob("ic_launcher_foreground.xml"): f.write_text(icon)
for f in (root/"app/src/main/res/drawable").glob("ic_launcher_monochrome.xml"): f.write_text(icon)

# Preserve the reflective ML Kit registrar constructors in release builds (R8 full mode).
with (root/"app/proguard-rules.pro").open("a") as f:
    f.write("\n# MangaVoice: retain ML Kit runtime and component discovery.\n-keep class * implements com.google.firebase.components.ComponentRegistrar { *; }\n-keep class com.google.mlkit.** { *; }\n-keep class com.google.android.gms.internal.mlkit_vision_text_common.** { *; }\n-keep class com.google.firebase.components.** { *; }\n")
replace("app/build.gradle.kts", "versionCode = 39", "versionCode = 41")
replace("app/build.gradle.kts", 'versionName = "0.21.3"', 'versionName = "0.21.3-mv3"')
