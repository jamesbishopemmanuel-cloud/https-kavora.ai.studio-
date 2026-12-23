package com.kavora.app

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.SecureRandom

data class MobileAppConfig(
    val appName:String="Kavora", val tagline:String="Your digital storefront",
    val announcement:String="", val showMarket:Boolean=true, val showStudio:Boolean=true,
    val showWallet:Boolean=true, val showAffiliates:Boolean=true, val showLibrary:Boolean=true,
    val maintenanceMode:Boolean=false, val websiteUrl:String="https://kavora.ai.studio",
    val supportUrl:String="https://kavora.ai.studio"
)

data class Product(
    val id:String, val title:String, val category:String, val priceCents:Long,
    val coverImageUrl:String, val sellerStoreName:String,
    val sellerUid:String="", val slug:String="", val description:String="",
    val currency:String="NGN", val affiliateEnabled:Boolean=false,
    val affiliateCommissionBps:Int=0, val fileName:String="", val fileSizeBytes:Long=0
)
data class Bank(val code:String,val name:String)
data class BankVerification(val bankName:String,val bankCode:String,val accountNumber:String,
                            val accountName:String,val verificationToken:String)
data class AffiliateLink(
    val id:String,val userUid:String,val productId:String,val productTitle:String,
    val productSlug:String,val commissionBps:Int,val code:String,val clicks:Long,
    val conversions:Long,val earnedCents:Long
)
data class CheckoutInit(val mode:String,val txRef:String,val checkoutUrl:String?)
data class PurchaseOrder(
    val id:String,val productTitle:String,val amountCents:Long,val currency:String,
    val fileDownloadUrl:String?,val fileName:String,val createdAt:String
)

class KavoraRepository {
    val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore = FirebaseConfig.firestore()
    private val http = OkHttpClient()
    private val gson = Gson()
    private val apiBase = "https://kavora.ai.studio"

    // Shared live configuration: edit appConfig/mobile in the same Firestore database
    // used by the Kavora website. Changes are pushed to installed apps in real time.
    fun observeMobileConfig(onChange:(MobileAppConfig)->Unit): com.google.firebase.firestore.ListenerRegistration =
        db.collection("appConfig").document("mobile").addSnapshotListener { snapshot, _ ->
            val d=snapshot?.data.orEmpty()
            onChange(MobileAppConfig(
                appName=d["appName"] as? String ?: "Kavora",
                tagline=d["tagline"] as? String ?: "Your digital storefront",
                announcement=d["announcement"] as? String ?: "",
                showMarket=d["showMarket"] as? Boolean ?: true,
                showStudio=d["showStudio"] as? Boolean ?: true,
                showWallet=d["showWallet"] as? Boolean ?: true,
                showAffiliates=d["showAffiliates"] as? Boolean ?: true,
                showLibrary=d["showLibrary"] as? Boolean ?: true,
                maintenanceMode=d["maintenanceMode"] as? Boolean ?: false,
                websiteUrl=d["websiteUrl"] as? String ?: "https://kavora.ai.studio",
                supportUrl=d["supportUrl"] as? String ?: "https://kavora.ai.studio"
            ))
        }

    fun observeProducts(onChange:(List<Product>)->Unit): com.google.firebase.firestore.ListenerRegistration =
        db.collection("products").whereEqualTo("isPublished",true).limit(100)
            .addSnapshotListener { snapshot, _ ->
                if(snapshot != null) onChange(snapshot.documents.map { mapProduct(it.id,it.data.orEmpty()) })
            }

    fun observeMyProducts(uid:String,onChange:(List<Product>)->Unit): com.google.firebase.firestore.ListenerRegistration =
        db.collection("products").whereEqualTo("sellerUid",uid).limit(100)
            .addSnapshotListener { snapshot, _ ->
                if(snapshot != null) onChange(snapshot.documents.map { mapProduct(it.id,it.data.orEmpty()) })
            }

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
            .set(mapOf("uid" to u.uid,"email" to email.trim(),"walletBalanceCents" to 0,"role" to "user")).await()
        return u
    }

    suspend fun products():List<Product> = db.collection("products").whereEqualTo("isPublished",true).limit(100).get().await().documents.map { mapProduct(it.id,it.data.orEmpty()) }
    suspend fun myProducts(uid:String):List<Product> = db.collection("products").whereEqualTo("sellerUid",uid).limit(100).get().await().documents.map { mapProduct(it.id,it.data.orEmpty()) }
    private fun mapProduct(id:String,d:Map<String,Any>):Product = Product(
        id=id,title=d["title"] as? String ?: "Untitled",category=d["category"] as? String ?: "Other",
        priceCents=(d["priceCents"] as? Number)?.toLong() ?: 0L,
        coverImageUrl=d["coverImageUrl"] as? String ?: "",
        sellerStoreName=d["sellerStoreName"] as? String ?: "Kavora Creator",
        sellerUid=d["sellerUid"] as? String ?: "",slug=d["slug"] as? String ?: id,
        description=d["description"] as? String ?: "",currency=d["currency"] as? String ?: "NGN",
        affiliateEnabled=d["affiliateEnabled"] as? Boolean ?: false,
        affiliateCommissionBps=(d["affiliateCommissionBps"] as? Number)?.toInt() ?: 0,
        fileName=d["fileName"] as? String ?: "",fileSizeBytes=(d["fileSizeBytes"] as? Number)?.toLong() ?: 0L
    )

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

    private suspend fun idToken():String = auth.currentUser?.getIdToken(false)?.await()?.token ?: error("Sign in required.")
    private suspend fun api(method:String,path:String,payload:Any?=null):String = withContext(Dispatchers.IO) {
        val builder=Request.Builder().url("$apiBase$path").header("Authorization","Bearer ${idToken()}")
            .header("Accept","application/json")
        if(payload!=null) builder.post(gson.toJson(payload).toRequestBody("application/json".toMediaType()))
        else builder.get()
        http.newCall(builder.build()).execute().use { r ->
            val body=r.body?.string().orEmpty()
            if(!r.isSuccessful) {
                val parsed=runCatching { gson.fromJson(body,Map::class.java)["error"] as? String }.getOrNull()
                error(parsed ?: "Server request failed (${r.code}).")
            }
            body
        }
    }

    suspend fun initializeCheckout(product:Product,buyerName:String,buyerEmail:String,affiliateCode:String):CheckoutInit {
        require(product.priceCents>=100) { "This product has an invalid price." }
        if(affiliateCode.isNotBlank()) runCatching { recordAffiliateClick(affiliateCode) }
        val response=api("POST","/api/payments/initialize",mapOf(
            "productId" to product.id,"productTitle" to product.title,
            "amountCents" to product.priceCents,"currency" to product.currency,
            "affiliateEnabled" to product.affiliateEnabled,
            "affiliateCommissionBps" to product.affiliateCommissionBps,
            "buyerName" to buyerName.trim(),"buyerEmail" to buyerEmail.trim(),
            "affiliateCode" to affiliateCode.trim().uppercase(),"paymentMethod" to "card,banktransfer"
        ))
        val d=gson.fromJson(response,Map::class.java)
        return CheckoutInit(d["mode"] as? String ?: "live",d["txRef"] as? String ?: error("Missing transaction reference."),
            d["checkoutUrl"] as? String)
    }

    suspend fun verifyCheckout(txRef:String,transactionId:String,product:Product):String {
        val response=api("POST","/api/payments/verify",mapOf(
            "txRef" to txRef.trim(),"transactionId" to transactionId.trim(),
            "expectedAmountCents" to product.priceCents,"expectedCurrency" to product.currency
        ))
        val d=gson.fromJson(response,Map::class.java)
        if(d["verified"] != true) error("Payment was not verified.")
        return d["flutterwaveTxId"] as? String ?: transactionId
    }

    suspend fun finalizePurchase(product:Product,txRef:String,flutterwaveTxId:String,affiliateCode:String) {
        val buyer=auth.currentUser ?: error("Sign in required.")
        val orderRef=db.collection("orders").document(txRef)
        val existing=orderRef.get().await()
        if(existing.exists()) {
            if(existing.getString("status")=="paid" && existing.getString("buyerUid")==buyer.uid) return
            error("This transaction reference has already been used.")
        }
        val sellerUid=product.sellerUid
        require(sellerUid.isNotBlank()) { "Product seller information is missing." }
        val sellerSnap=db.collection("users").document(sellerUid).get().await()
        require(sellerSnap.exists()) { "Seller account could not be found." }
        val buyerProfile=db.collection("users").document(buyer.uid).get().await()
        val buyerName=buyerProfile.getString("displayName") ?: buyer.displayName ?: buyer.email?.substringBefore("@") ?: "Customer"
        val buyerEmail=buyer.email ?: ""
        val delivery=db.collection("products").document(product.id).collection("delivery").document("file").get().await()
        val downloadUrl=delivery.getString("fileDownloadUrl")
        var affiliateUid:String?=null
        var affiliateLinkId:String?=null
        var commissionBps=0
        val clean=affiliateCode.trim().uppercase()
        if(clean.isNotBlank() && product.affiliateEnabled) {
            val codeSnap=db.collection("affiliateCodes").document(clean).get().await()
            if(codeSnap.exists()) {
                val d=codeSnap.data.orEmpty()
                val candidate=d["userUid"] as? String
                val candidateProduct=d["productId"] as? String
                if(!candidate.isNullOrBlank() && candidate!=buyer.uid && candidate!=sellerUid && candidateProduct==product.id) {
                    affiliateUid=candidate
                    affiliateLinkId=d["linkId"] as? String
                    commissionBps=(d["commissionBps"] as? Number)?.toInt() ?: product.affiliateCommissionBps
                }
            }
        }
        val amount=product.priceCents
        val platformFee=(amount*500+5000)/10000
        val commission=if(affiliateUid!=null) (amount*commissionBps+5000)/10000 else 0L
        val sellerNet=(amount-platformFee-commission).coerceAtLeast(0)
        val batch=db.batch()
        val order=hashMapOf<String,Any?>(
            "txRef" to txRef,"flutterwaveTxId" to flutterwaveTxId,"buyerUid" to buyer.uid,
            "buyerEmail" to buyerEmail,"buyerName" to buyerName,"sellerUid" to sellerUid,
            "sellerStoreName" to product.sellerStoreName,"sellerStoreSlug" to (sellerSnap.getString("storeSlug") ?: ""),
            "productId" to product.id,"productTitle" to product.title,"productSlug" to product.slug,
            "productCategory" to product.category,"coverImageUrl" to product.coverImageUrl,
            "fileName" to product.fileName,"fileSizeBytes" to product.fileSizeBytes,
            "fileDownloadUrl" to downloadUrl,"affiliateUserUid" to affiliateUid,"affiliateLinkId" to affiliateLinkId,
            "amountCents" to amount,"currency" to product.currency,"platformFeeCents" to platformFee,
            "affiliateCommissionCents" to commission,"sellerNetCents" to sellerNet,
            "status" to "paid","paymentProvider" to "flutterwave","downloadCount" to 0,
            "createdAt" to FieldValue.serverTimestamp(),"paidAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        batch.set(orderRef,order)
        batch.update(db.collection("products").document(product.id),mapOf("salesCount" to FieldValue.increment(1),"updatedAt" to FieldValue.serverTimestamp()))
        batch.update(db.collection("users").document(sellerUid),mapOf("totalSales" to FieldValue.increment(1),"updatedAt" to FieldValue.serverTimestamp()))
        if(sellerUid!=buyer.uid && sellerNet>0) {
            batch.update(db.collection("users").document(sellerUid).collection("private").document("info"),mapOf("walletBalanceCents" to FieldValue.increment(sellerNet),"updatedAt" to FieldValue.serverTimestamp()))
            batch.set(db.collection("walletTransactions").document(),mapOf(
                "userUid" to sellerUid,"type" to "sale","direction" to "credit","amountCents" to sellerNet,
                "currency" to product.currency,"balanceAfterCents" to sellerNet,"reference" to txRef,
                "description" to "Sale of ${product.title}","createdAt" to FieldValue.serverTimestamp()))
            batch.set(db.collection("notifications").document(),mapOf(
                "userUid" to sellerUid,"title" to "New sale completed","message" to "$buyerName bought ${product.title}.",
                "category" to "sale","isRead" to false,"createdAt" to FieldValue.serverTimestamp()))
        }
        if(affiliateUid!=null && affiliateLinkId!=null && commission>0) {
            batch.update(db.collection("affiliateLinks").document(affiliateLinkId!!),mapOf(
                "conversions" to FieldValue.increment(1),"earnedCents" to FieldValue.increment(commission),"updatedAt" to FieldValue.serverTimestamp()))
            batch.update(db.collection("users").document(affiliateUid!!).collection("private").document("info"),
                mapOf("walletBalanceCents" to FieldValue.increment(commission),"updatedAt" to FieldValue.serverTimestamp()))
            batch.set(db.collection("walletTransactions").document(),mapOf(
                "userUid" to affiliateUid,"type" to "affiliate_commission","direction" to "credit",
                "amountCents" to commission,"currency" to product.currency,"balanceAfterCents" to commission,
                "reference" to txRef,"description" to "Affiliate commission for ${product.title}","createdAt" to FieldValue.serverTimestamp()))
            batch.set(db.collection("notifications").document(),mapOf(
                "userUid" to affiliateUid,"title" to "Affiliate commission earned",
                "message" to "Your referral converted a sale of ${product.title}.","category" to "affiliate",
                "isRead" to false,"createdAt" to FieldValue.serverTimestamp()))
        }
        batch.set(db.collection("notifications").document(),mapOf(
            "userUid" to buyer.uid,"title" to "Purchase confirmed",
            "message" to "${product.title} is now in your Library.","category" to "purchase",
            "isRead" to false,"createdAt" to FieldValue.serverTimestamp()))
        batch.commit().await()
    }

    suspend fun listLibrary(uid:String):List<PurchaseOrder> =
        db.collection("orders").whereEqualTo("buyerUid",uid).whereEqualTo("status","paid").limit(100).get().await().documents.map {
            PurchaseOrder(it.id,it.getString("productTitle") ?: "Digital product",
                it.getLong("amountCents") ?: 0,it.getString("currency") ?: "NGN",
                it.getString("fileDownloadUrl"),it.getString("fileName") ?: "download",
                it.getTimestamp("createdAt")?.toDate()?.toString() ?: "")
        }.sortedByDescending { it.createdAt }

    suspend fun incrementDownload(orderId:String) {
        db.collection("orders").document(orderId).update("downloadCount",FieldValue.increment(1),"updatedAt",FieldValue.serverTimestamp()).await()
    }

    suspend fun listAffiliateLinks(uid:String):List<AffiliateLink> =
        db.collection("affiliateLinks").whereEqualTo("userUid",uid).limit(100).get().await().documents.map { d ->
            val x=d.data.orEmpty()
            AffiliateLink(d.id,uid,x["productId"] as? String ?: "",x["productTitle"] as? String ?: "",
                x["productSlug"] as? String ?: "",(x["commissionBps"] as? Number)?.toInt() ?: 0,
                x["code"] as? String ?: "",(x["clicks"] as? Number)?.toLong() ?: 0,
                (x["conversions"] as? Number)?.toLong() ?: 0,(x["earnedCents"] as? Number)?.toLong() ?: 0)
        }
    suspend fun eligibleAffiliateProducts(uid:String):List<Product> =
        products().filter { it.affiliateEnabled && it.affiliateCommissionBps>0 && it.sellerUid!=uid }
    suspend fun createAffiliateLink(uid:String,displayName:String,product:Product):AffiliateLink {
        require(product.affiliateEnabled && product.affiliateCommissionBps>0) { "Affiliate programme is disabled for this product." }
        require(product.sellerUid!=uid) { "You cannot promote your own product." }
        val existing=db.collection("affiliateLinks").whereEqualTo("userUid",uid).whereEqualTo("productId",product.id).limit(1).get().await()
        if(!existing.isEmpty) return listAffiliateLinks(uid).first { it.id==existing.documents.first().id }
        val alphabet="ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random=SecureRandom()
        val code="${displayName.filter { it.isLetterOrDigit() }.take(4).uppercase().ifBlank { "KAV" }}-"+(1..5).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
        val linkRef=db.collection("affiliateLinks").document()
        val data=mapOf("userUid" to uid,"productId" to product.id,"productTitle" to product.title.take(120),
            "productSlug" to product.slug.take(90),"productPriceCents" to product.priceCents,
            "productCoverImageUrl" to product.coverImageUrl,"commissionBps" to product.affiliateCommissionBps,
            "code" to code,"clicks" to 0,"conversions" to 0,"earnedCents" to 0,
            "createdAt" to FieldValue.serverTimestamp(),"updatedAt" to FieldValue.serverTimestamp())
        val batch=db.batch()
        batch.set(linkRef,data)
        batch.set(db.collection("affiliateCodes").document(code),mapOf("code" to code,"linkId" to linkRef.id,
            "userUid" to uid,"productId" to product.id,"commissionBps" to product.affiliateCommissionBps,
            "clicks" to 0,"createdAt" to FieldValue.serverTimestamp()))
        batch.commit().await()
        return AffiliateLink(linkRef.id,uid,product.id,product.title,product.slug,product.affiliateCommissionBps,code,0,0,0)
    }
    suspend fun recordAffiliateClick(code:String) {
        val codeRef=db.collection("affiliateCodes").document(code.trim().uppercase())
        val snap=codeRef.get().await()
        if(!snap.exists()) return
        val batch=db.batch()
        batch.update(codeRef,"clicks",FieldValue.increment(1))
        val linkId=snap.getString("linkId")
        if(!linkId.isNullOrBlank()) batch.update(db.collection("affiliateLinks").document(linkId),"clicks",FieldValue.increment(1),"updatedAt",FieldValue.serverTimestamp())
        batch.commit().await()
    }

    suspend fun banks():List<Bank> = withContext(Dispatchers.IO) {
        val req=Request.Builder().url("$apiBase/api/banks/ng").header("Authorization","Bearer ${idToken()}").build()
        http.newCall(req).execute().use { r ->
            val body=r.body?.string().orEmpty(); if(!r.isSuccessful) error(body)
            val list=gson.fromJson(body,Map::class.java)["banks"] as? List<Map<String,Any>>?:emptyList()
            list.map { Bank(it["code"].toString(),it["name"].toString()) }
        }
    }
    suspend fun verifyBank(code:String,account:String):BankVerification = withContext(Dispatchers.IO) {
        val body=gson.toJson(mapOf("bankCode" to code,"accountNumber" to account))
        val req=Request.Builder().url("$apiBase/api/banks/verify").header("Authorization","Bearer ${idToken()}")
            .post(body.toRequestBody("application/json".toMediaType())).build()
        http.newCall(req).execute().use { r -> val text=r.body?.string().orEmpty(); if(!r.isSuccessful) error(text); gson.fromJson(text,BankVerification::class.java) }
    }
    suspend fun saveBank(v:BankVerification) {
        val uid=auth.currentUser?.uid?:error("Sign in required.")
        val body=gson.toJson(mapOf("verificationToken" to v.verificationToken))
        withContext(Dispatchers.IO) {
            val req=Request.Builder().url("$apiBase/api/banks/validate-token").header("Authorization","Bearer ${idToken()}")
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