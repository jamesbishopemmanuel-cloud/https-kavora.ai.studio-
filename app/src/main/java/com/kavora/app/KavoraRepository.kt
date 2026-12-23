package com.kavora.app

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Product(val id:String, val title:String, val category:String, val priceCents:Long,
                   val coverImageUrl:String, val sellerStoreName:String)
data class Bank(val code:String,val name:String)
data class BankVerification(val bankName:String,val bankCode:String,val accountNumber:String,
                            val accountName:String,val verificationToken:String)

class KavoraRepository {
    val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore = FirebaseConfig.firestore()
    private val http = OkHttpClient()
    private val gson = Gson()
    private val apiBase = "https://kavora.ai.studio"

    suspend fun signIn(email:String,password:String):FirebaseUser =
        auth.signInWithEmailAndPassword(email.trim(),password).await().user ?: error("No user returned.")
    suspend fun register(email:String,password:String,name:String):FirebaseUser {
        val u=auth.createUserWithEmailAndPassword(email.trim(),password).await().user ?: error("Registration failed.")
        val slug=name.lowercase().replace(Regex("[^a-z0-9]+"),"-").trim('-')+"-"+u.uid.take(6)
        db.collection("users").document(u.uid).set(mapOf("uid" to u.uid,"email" to email.trim(),
            "displayName" to name.trim(),"storeSlug" to slug,"storeName" to "$name's Store",
            "storeBio" to "Digital creator sharing curated resources on Kavora.",
            "affiliateCode" to "KVR-"+u.uid.take(6).uppercase(),"role" to "user",
            "totalSales" to 0,"createdAt" to FieldValue.serverTimestamp())).await()
        db.collection("users").document(u.uid).collection("private").document("info")
            .set(mapOf("walletBalanceCents" to 0)).await()
        return u
    }
    suspend fun products():List<Product> = db.collection("products").whereEqualTo("isPublished",true).limit(100).get().await().documents.map {
        Product(it.id,it.getString("title")?:"Untitled",it.getString("category")?:"Other",
            it.getLong("priceCents")?:0,it.getString("coverImageUrl")?:"",
            it.getString("sellerStoreName")?:"Kavora Creator")
    }
    suspend fun myProducts(uid:String):List<Product> = db.collection("products").whereEqualTo("sellerUid",uid).limit(100).get().await().documents.map {
        Product(it.id,it.getString("title")?:"Untitled",it.getString("category")?:"Other",
            it.getLong("priceCents")?:0,it.getString("coverImageUrl")?:"",
            it.getString("sellerStoreName")?:"My Store")
    }
    suspend fun createProduct(title:String,description:String,category:String,priceNaira:Long) {
        val u=auth.currentUser?:error("Sign in required.")
        val profile=db.collection("users").document(u.uid).get().await()
        db.collection("products").add(mapOf("sellerUid" to u.uid,"sellerName" to (profile.getString("displayName")?:u.email),
            "sellerStoreName" to (profile.getString("storeName")?:"My Store"),"sellerStoreSlug" to (profile.getString("storeSlug")?:""),
            "slug" to title.lowercase().replace(Regex("[^a-z0-9]+"),"-")+"-"+System.currentTimeMillis(),
            "title" to title.trim(),"subtitle" to "","description" to description.trim(),"category" to category,
            "priceCents" to priceNaira*100,"currency" to "NGN","coverImageUrl" to "",
            "fileName" to "","fileSizeBytes" to 0,"fileMimeType" to "application/octet-stream","storageKey" to "",
            "affiliateEnabled" to true,"affiliateCommissionBps" to 1500,"isPublished" to true,
            "salesCount" to 0,"viewsCount" to 0,"createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp())).await()
    }
    suspend fun banks():List<Bank> = withContext(Dispatchers.IO) {
        val token=auth.currentUser?.getIdToken(false)?.await()?.token?:error("Sign in required.")
        val req=Request.Builder().url("$apiBase/api/banks/ng").header("Authorization","Bearer $token").build()
        http.newCall(req).execute().use { r ->
            val body=r.body?.string().orEmpty(); if(!r.isSuccessful) error(body)
            val list=gson.fromJson(body,Map::class.java)["banks"] as? List<Map<String,Any>>?:emptyList()
            list.map { Bank(it["code"].toString(),it["name"].toString()) }
        }
    }
    suspend fun verifyBank(code:String,account:String):BankVerification = withContext(Dispatchers.IO) {
        val token=auth.currentUser?.getIdToken(false)?.await()?.token?:error("Sign in required.")
        val body=gson.toJson(mapOf("bankCode" to code,"accountNumber" to account))
        val req=Request.Builder().url("$apiBase/api/banks/verify").header("Authorization","Bearer $token")
            .post(body.toRequestBody("application/json".toMediaType())).build()
        http.newCall(req).execute().use { r -> val text=r.body?.string().orEmpty(); if(!r.isSuccessful) error(text); gson.fromJson(text,BankVerification::class.java) }
    }
    suspend fun saveBank(v:BankVerification) {
        val uid=auth.currentUser?.uid?:error("Sign in required.")
        val token=auth.currentUser?.getIdToken(false)?.await()?.token?:error("Sign in required.")
        val body=gson.toJson(mapOf("verificationToken" to v.verificationToken))
        withContext(Dispatchers.IO) {
            val req=Request.Builder().url("$apiBase/api/banks/validate-token").header("Authorization","Bearer $token")
                .post(body.toRequestBody("application/json".toMediaType())).build()
            http.newCall(req).execute().use { if(!it.isSuccessful) error(it.body?.string()?: "Token validation failed.") }
        }
        db.collection("users").document(uid).collection("private").document("info").update(
            mapOf("bankName" to v.bankName,"bankCode" to v.bankCode,"accountNumber" to v.accountNumber,
                "accountName" to v.accountName,"bankVerifiedAt" to FieldValue.serverTimestamp())).await()
    }
    suspend fun requestWithdrawal(amountNaira:Long) {
        require(amountNaira>0) { "Enter a valid amount." }
        val uid=auth.currentUser?.uid?:error("Sign in required.")
        val p=db.collection("users").document(uid).collection("private").document("info").get().await()
        val bank=p.getString("bankName")?:error("Verify and save a bank account first.")
        val account=p.getString("accountNumber")?:error("No bank account saved.")
        val name=p.getString("accountName")?:error("No verified account name.")
        db.collection("withdrawals").add(mapOf("userUid" to uid,"amountCents" to amountNaira*100,
            "currency" to "NGN","bankName" to bank,"accountNumber" to account,"accountName" to name,
            "status" to "pending","createdAt" to FieldValue.serverTimestamp())).await()
    }
}
