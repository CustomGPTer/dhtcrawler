// SPDX-License-Identifier: GPL-3.0-only
// DHT Crawler – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.dhtcrawler

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.os.Build
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PinCodec {
    fun valid(pin:CharArray)=pin.size in 6..12&&pin.all{it in '0'..'9'}
    fun salt()=ByteArray(16).also{SecureRandom().nextBytes(it)}
    fun derive(pin:CharArray,salt:ByteArray):ByteArray{require(valid(pin)&&salt.size==16);val spec=PBEKeySpec(pin,salt,210_000,256);return try{SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded}finally{spec.clearPassword()}}
    fun verify(pin:CharArray,salt:ByteArray,expected:ByteArray):Boolean{if(!valid(pin)||salt.size!=16||expected.size!=32)return false;val actual=derive(pin,salt);return try{MessageDigest.isEqual(actual,expected)}finally{actual.fill(0)}}
    fun delayMillis(failures:Int):Long=if(failures<5)0 else (30_000L shl (failures-5).coerceIn(0,5)).coerceAtMost(900_000L)
    fun hex(data:ByteArray)=data.joinToString(""){"%02x".format(it.toInt() and 255)}
    fun unhex(s:String):ByteArray{require(s.length in setOf(32,64)&&s.matches(Regex("[0-9a-f]{32}|[0-9a-f]{64}")));return ByteArray(s.length/2){s.substring(it*2,it*2+2).toInt(16).toByte()}}
}

class PinStore(context:Context) {
    private val prefs=context.getSharedPreferences("app_security",Context.MODE_PRIVATE)
    val enabled get()=prefs.getBoolean("enabled",false)
    val biometric get()=prefs.getBoolean("biometric",false)
    val timeout get()=prefs.getLong("timeout",30_000L).coerceIn(0,300_000L)
    fun setTimeout(value:Long){prefs.edit().putLong("timeout",value.coerceIn(0,300_000L)).apply()}
    fun setBiometric(value:Boolean){prefs.edit().putBoolean("biometric",value).apply()}
    fun setPin(pin:CharArray){val salt=PinCodec.salt();val hash=PinCodec.derive(pin,salt);try{check(prefs.edit().putBoolean("enabled",true).putString("salt",PinCodec.hex(salt)).putString("hash",PinCodec.hex(hash)).putInt("failures",0).remove("blockedUntil").commit()){ "Unable to save app lock." }}finally{hash.fill(0);salt.fill(0)}}
    fun disable(){check(prefs.edit().clear().commit()){ "Unable to remove app lock." }}
    fun remaining():Long=(prefs.getLong("blockedUntil",0)-System.currentTimeMillis()).coerceIn(0,900_000L)
    fun resetFailures(){prefs.edit().putInt("failures",0).remove("blockedUntil").apply()}
    // Persist unsuccessful attempts before returning, including across process termination.
    @android.annotation.SuppressLint("ApplySharedPref") @Synchronized fun attempt(pin:CharArray):Boolean{
        if(!enabled||remaining()>0)return false
        val valid=try{PinCodec.verify(pin,PinCodec.unhex(prefs.getString("salt","").orEmpty()),PinCodec.unhex(prefs.getString("hash","").orEmpty()))}catch(_:Exception){false}
        if(valid){resetFailures();return true}
        val count=(prefs.getInt("failures",0)+1).coerceIn(1,1000);val wait=PinCodec.delayMillis(count)
        prefs.edit().putInt("failures",count).putLong("blockedUntil",System.currentTimeMillis()+wait).commit();return false
    }
    companion object {
        fun biometricAvailable(context:Context):Boolean=Build.VERSION.SDK_INT>=30&&try{context.getSystemService(BiometricManager::class.java).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)==BiometricManager.BIOMETRIC_SUCCESS}catch(_:Exception){false}
    }
}
