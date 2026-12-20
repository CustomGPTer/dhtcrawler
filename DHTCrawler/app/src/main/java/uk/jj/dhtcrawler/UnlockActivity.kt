// SPDX-License-Identifier: GPL-3.0-only
// DHT Crawler – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.dhtcrawler

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.*

/** Non-exported authentication gate. The caller treats every non-success result as locked. */
class UnlockActivity:Activity(){
    private lateinit var store:PinStore;private lateinit var input:EditText;private lateinit var status:TextView;private lateinit var submit:Button
    private val handler=Handler(Looper.getMainLooper());private var signal:CancellationSignal?=null;private var verifying=false;private var showingDelay=false
    private val navy=Color.rgb(8,17,30);private val cyan=Color.rgb(5,209,224);private val green=Color.rgb(0,210,153);private val white=Color.rgb(232,243,254);private val muted=Color.rgb(145,165,190)
    private fun dp(n:Int)=(n*resources.displayMetrics.density+.5f).toInt()
    private fun text(s:String,size:Int,col:Int,bold:Boolean=false)=TextView(this).apply{text=s;textSize=size.toFloat();setTextColor(col);gravity=Gravity.CENTER;if(bold)setTypeface(Typeface.DEFAULT,Typeface.BOLD)}
    @Suppress("DEPRECATION") override fun onCreate(state:Bundle?){super.onCreate(state);setResult(RESULT_CANCELED);store=PinStore(this);window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);if(Build.VERSION.SDK_INT<35)window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val wrapper=ScrollView(this).apply{isFillViewport=true;background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(Color.rgb(7,35,51),navy,Color.rgb(24,18,44)))}
        if(Build.VERSION.SDK_INT>=35)wrapper.setOnApplyWindowInsetsListener{v,insets->val p=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime());v.setPadding(p.left,p.top,p.right,p.bottom);insets}
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(dp(30),dp(40),dp(30),dp(30))};wrapper.addView(root,FrameLayout.LayoutParams(-1,-2));setContentView(wrapper)
        val icon=ImageView(this).apply{setImageResource(R.drawable.icon);contentDescription="DHT Crawler"};root.addView(icon,LinearLayout.LayoutParams(dp(96),dp(96)))
        fun add(v:android.view.View,margin:Int=12){root.addView(v,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(margin)})}
        add(text("DHT Crawler",31,white,true),16);add(text("Catalogue locked",18,cyan,true),2);add(text("Enter your app PIN to unlock your private catalogue.",15,muted),14)
        input=EditText(this).apply{hint="App PIN";setTextColor(white);setHintTextColor(muted);inputType=InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD;filters=arrayOf(InputFilter.LengthFilter(12));imeOptions=EditorInfo.IME_ACTION_DONE;gravity=Gravity.CENTER;textSize=21f;isSingleLine=true;setPadding(dp(18),dp(12),dp(18),dp(12));background=GradientDrawable().apply{setColor(Color.rgb(17,31,50));cornerRadius=dp(18).toFloat();setStroke(dp(1),Color.rgb(42,79,99))}};add(input,24)
        status=text("",14,muted);add(status,6)
        submit=Button(this).apply{setText(R.string.unlock);setTextColor(navy);isAllCaps=false;textSize=17f;background=GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,intArrayOf(cyan,green)).apply{cornerRadius=dp(18).toFloat()};minHeight=dp(54);setOnClickListener{verify()}};add(submit)
        input.setOnEditorActionListener{_,action,_->if(action==EditorInfo.IME_ACTION_DONE){verify();true}else false}
        if(store.biometric&&PinStore.biometricAvailable(this)){add(Button(this).apply{setText(R.string.unlock_biometrics);isAllCaps=false;setTextColor(cyan);background=GradientDrawable().apply{setColor(Color.rgb(17,31,50));cornerRadius=dp(18).toFloat();setStroke(dp(1),Color.rgb(24,85,100))};setOnClickListener{biometric()}})}
        add(text("Privacy by design",13,muted),23);tick()
    }
    private fun tick(){if(isFinishing||isDestroyed)return;val left=store.remaining();if(left>0){showingDelay=true;submit.isEnabled=false;val seconds=((left+999)/1000).toInt();status.text=resources.getQuantityString(R.plurals.pin_retry,seconds,seconds)}else if(!verifying){submit.isEnabled=true;if(showingDelay){showingDelay=false;status.text=null}};handler.postDelayed({tick()},1000)}
    private fun verify(){if(verifying||store.remaining()>0)return;val pin=CharArray(input.text.length){input.text[it]};input.text.clear();if(!PinCodec.valid(pin)){pin.fill('\u0000');status.setText(R.string.pin_required);return};verifying=true;submit.isEnabled=false;status.setText(R.string.pin_checking);Thread{val ok=try{store.attempt(pin)}catch(_:Exception){false}finally{pin.fill('\u0000')};runOnUiThread{if(isFinishing||isDestroyed)return@runOnUiThread;verifying=false;if(ok)success()else{status.setText(R.string.pin_wrong);submit.isEnabled=store.remaining()==0L}}}.start()}
    private fun biometric(){if(Build.VERSION.SDK_INT<30||verifying||signal!=null||!store.biometric||!PinStore.biometricAvailable(this))return;val s=CancellationSignal();signal=s;try{BiometricPrompt.Builder(this).setTitle("Unlock DHT Crawler").setSubtitle("Authenticate with your device biometrics").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButton("Use app PIN",mainExecutor){_,_->signal=null}.build().authenticate(s,mainExecutor,object:BiometricPrompt.AuthenticationCallback(){override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult?){signal=null;if(!isFinishing&&!isDestroyed){store.resetFailures();success()}};override fun onAuthenticationError(errorCode:Int,errString:CharSequence?){signal=null;if(!isFinishing&&!isDestroyed)status.setText(R.string.pin_fallback)};override fun onAuthenticationFailed(){if(!isFinishing&&!isDestroyed)status.setText(R.string.biometric_failed)}})}catch(_:Exception){signal=null;status.setText(R.string.biometric_unavailable)}}
    private fun success(){setResult(RESULT_OK);finish()}
    override fun onDestroy(){signal?.cancel();signal=null;handler.removeCallbacksAndMessages(null);super.onDestroy()}
}
