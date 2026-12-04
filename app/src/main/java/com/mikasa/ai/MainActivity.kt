package com.mikasa.ai

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.OutputStreamWriter
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {
 private val executor = Executors.newSingleThreadExecutor()
 private val prefs by lazy { getSharedPreferences("mikasa", MODE_PRIVATE) }
 private var token: String? = null
 private var provider = "openai"
 private var tts: TextToSpeech? = null
 private val history = JSONArray()
 private lateinit var root: LinearLayout
 private lateinit var status: TextView
 private lateinit var chat: TextView
 private lateinit var message: EditText
 private val bg = 0xFF101116.toInt()
 private val card = 0xFF20232D.toInt()
 private val fg = 0xFFF4F4F7.toInt()
 private val accent = 0xFFB79CFF.toInt()

 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  token = prefs.getString("token", null)
  tts = TextToSpeech(this, this)
  if (token == null) authScreen() else chatScreen()
 }
 private fun layout(title: String) {
  root = LinearLayout(this).apply { orientation=1; setPadding(18,24,18,16); setBackgroundColor(bg) }
  root.addView(TextView(this).apply { text=title; textSize=27f; setTextColor(fg); setPadding(0,8,0,10) })
  status = TextView(this).apply { setTextColor(0xFFB8BBC6.toInt()); textSize=13f }
  root.addView(status)
  setContentView(root)
 }
 private fun edit(h: String, pass: Boolean=false) = EditText(this).apply {
  hint=h; setTextColor(fg); setHintTextColor(0xFF9DA2B0.toInt()); setSingleLine(true); setPadding(12,8,12,8)
  if(pass) inputType=129
  background=android.graphics.drawable.GradientDrawable().apply { setColor(card); cornerRadius=16f }
 }
 private fun btn(s: String, f: () -> Unit) = Button(this).apply {
  text=s; setTextColor(bg); backgroundTintList=android.content.res.ColorStateList.valueOf(accent); setOnClickListener { f() }
 }
 private fun lp()=LinearLayout.LayoutParams(-1,-2).apply { topMargin=6; bottomMargin=6 }

 private fun authScreen() {
  layout("Mikasa AI")
  root.addView(TextView(this).apply { text="Your personal AI assistant"; setTextColor(fg) })
  val email=edit("Email address"); val password=edit("Password",true)
  root.addView(email,lp()); root.addView(password,lp())
  root.addView(btn("Sign in") { auth(email.text.toString(),password.text.toString(),false) },lp())
  root.addView(btn("Create account") { auth(email.text.toString(),password.text.toString(),true) },lp())
  root.addView(TextView(this).apply { text="Supabase account required. Provider API keys remain server-side."; setTextColor(0xFF9DA2B0.toInt()) })
 }
 private fun auth(email:String, pass:String, signup:Boolean) {
  if(email.isBlank() || pass.length<6) { status.text="Email and password (6+ characters) required."; return }
  status.text="Connecting…"
  executor.execute {
   try {
    val p=if(signup) "/auth/v1/signup" else "/auth/v1/token?grant_type=password"
    val res=post(p,JSONObject().put("email",email).put("password",pass),null)
    val t=res.optString("access_token")
    runOnUiThread {
     if(t.isNotBlank()) { token=t; prefs.edit().putString("token",t).apply(); chatScreen() }
     else status.text=if(signup) "Check your email if confirmation is required, then sign in." else res.optString("msg",res.optString("message","Sign in failed."))
    }
   } catch(e:Exception) { runOnUiThread { status.text="Network error: "+e.message } }
  }
 }
 private fun chatScreen() {
  layout("Mikasa AI")
  val top=LinearLayout(this).apply { orientation=0; gravity=Gravity.CENTER_VERTICAL }
  val choose=Spinner(this)
  choose.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("OpenAI","Gemini"))
  choose.onItemSelectedListener=object:AdapterView.OnItemSelectedListener {
   override fun onNothingSelected(p:AdapterView<*>?) {}
   override fun onItemSelected(p:AdapterView<*>?,v:View?,pos:Int,id:Long) { provider=if(pos==1) "gemini" else "openai" }
  }
  top.addView(choose,LinearLayout.LayoutParams(0,-2,1f))
  top.addView(btn("Sign out") { prefs.edit().clear().apply(); token=null; while(history.length()>0) history.remove(history.length()-1); authScreen() })
  root.addView(top)
  chat=TextView(this).apply { text="Mikasa: হ্যালো! আমি Mikasa AI। কীভাবে সাহায্য করতে পারি?\n"; setTextColor(fg); textSize=15f; setPadding(12,12,12,12) }
  val scroll=ScrollView(this).apply { setBackgroundColor(card); addView(chat) }
  root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
  message=edit("Message Mikasa…"); root.addView(message,lp())
  val row=LinearLayout(this).apply { orientation=0 }
  row.addView(btn("Voice") { voice() },LinearLayout.LayoutParams(0,-2,1f))
  row.addView(btn("Send") { send() },LinearLayout.LayoutParams(0,-2,1f))
  root.addView(row)
  root.addView(btn("Speak last reply") {
   val last=chat.text.toString().substringAfterLast("Mikasa: ","")
   if(last.isNotBlank()) tts?.speak(last,TextToSpeech.QUEUE_FLUSH,null,"last")
  },lp())
 }
 private fun send() {
  val prompt=message.text.toString().trim(); val bearer=token ?: return
  if(prompt.isEmpty()) return
  message.setText(""); chat.append("You: "+prompt+"\n"); status.text="Thinking…"
  executor.execute {
   try {
    val res=post("/functions/v1/ai-chat",JSONObject().put("provider",provider).put("prompt",prompt).put("history",history),bearer)
    val reply=res.optString("reply")
    if(reply.isBlank()) throw Exception(res.optString("error","No response"))
    history.put(JSONObject().put("role","user").put("content",prompt))
    history.put(JSONObject().put("role","assistant").put("content",reply))
    runOnUiThread { chat.append("Mikasa: "+reply+"\n\n"); status.text="Ready" }
   } catch(e:Exception) { runOnUiThread { chat.append("Error: "+e.message+"\n"); status.text="Request failed" } }
  }
 }
 private fun voice() {
  if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
   requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),41); return
  }
  val i=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
   putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
   putExtra(RecognizerIntent.EXTRA_LANGUAGE,"bn-BD")
  }
  try { startActivityForResult(i,42) } catch(e:Exception) { status.text="Speech recognition unavailable." }
 }
 @Deprecated("Android 11 compatibility")
 override fun onActivityResult(req:Int,res:Int,data:Intent?) {
  super.onActivityResult(req,res,data)
  if(req==42 && res==RESULT_OK) {
   val spoken=data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
   if(!spoken.isNullOrBlank()) { message.setText(spoken); send() }
  }
 }
 private fun post(path:String,body:JSONObject,bearer:String?):JSONObject {
  val c=URL(BuildConfig.SUPABASE_URL+path).openConnection() as HttpURLConnection
  c.requestMethod="POST"; c.connectTimeout=20000; c.readTimeout=60000; c.doOutput=true
  c.setRequestProperty("Content-Type","application/json")
  c.setRequestProperty("apikey",BuildConfig.SUPABASE_KEY)
  c.setRequestProperty("Authorization","Bearer "+(bearer ?: BuildConfig.SUPABASE_KEY))
  OutputStreamWriter(c.outputStream,Charsets.UTF_8).use { it.write(body.toString()) }
  val stream=if(c.responseCode in 200..299) c.inputStream else c.errorStream
  val raw=stream.bufferedReader().use { it.readText() }; c.disconnect()
  return JSONObject(raw)
 }
 override fun onInit(result:Int) { if(result==TextToSpeech.SUCCESS) tts?.language=Locale("bn","BD") }
 override fun onDestroy() { tts?.shutdown(); executor.shutdown(); super.onDestroy() }
}
