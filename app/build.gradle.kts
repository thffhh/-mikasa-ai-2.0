plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
 namespace = "com.mikasa.ai"
 compileSdk = 35
 defaultConfig {
  applicationId = "com.mikasa.ai"
  minSdk = 23
  targetSdk = 35
  versionCode = 1
  versionName = "1.0.0"
  buildConfigField("String","SUPABASE_URL","\"https://jwnwfzeglebihqjchrsq.supabase.co\"")
  buildConfigField("String","SUPABASE_KEY","\"sb_publishable_ziAgYmCYCRG6qV4o72KwGA_TrHJKuYe\"")
 }
 buildFeatures { buildConfig = true }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}
