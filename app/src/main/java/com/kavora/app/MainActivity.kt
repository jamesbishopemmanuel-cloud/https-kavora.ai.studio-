// Native commerce upgrade: Flutterwave checkout, purchase library and affiliate hub.
package com.kavora.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val Blue=Color(0xFF3478F6)
private val Violet=Color(0xFF7658E8)
private val Muted=Color(0xFF7B8499)

class MainActivity:ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        FirebaseConfig.initialize(this)
        setContent { KavoraNativeApp(KavoraRepository()) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KavoraNativeApp(repo:KavoraRepository) {
    var user by remember { mutableStateOf(repo.auth.currentUser) }
    var tab by remember { mutableStateOf("Home") }
    var products by remember { mutableStateOf(emptyList<Product>()) }
    var mine by remember { mutableStateOf(emptyList<Product>()) }
    var selectedProduct by remember { mutableStateOf<Product?>(null) }
    var notice by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var remoteConfig by remember { mutableStateOf(MobileAppConfig()) }
    val scope=rememberCoroutineScope()
    fun reload() { scope.launch { loading=true; try { products=repo.products(); user?.let { mine=repo.myProducts(it.uid) } } catch(e:Exception){notice=e.message?:"Could not load data"}; loading=false } }
    DisposableEffect(user?.uid) {
        val configListener=repo.observeMobileConfig { remoteConfig=it }
        val productListener=repo.observeProducts { products=it }
        val mineListener=user?.uid?.let { uid -> repo.observeMyProducts(uid) { mine=it } }
        onDispose {
            configListener.remove()
            productListener.remove()
            mineListener?.remove()
        }
    }
    LaunchedEffect(remoteConfig.maintenanceMode) {
        if(remoteConfig.maintenanceMode) notice="Kavora is temporarily under maintenance. Please try again shortly."
    }
    MaterialTheme(colorScheme=lightColorScheme(primary=Blue,background=Color(0xFFF5F7FC),surface=Color.White)) {
        if(user==null) LoginScreen(repo,{user=repo.auth.currentUser;tab="Home"},{notice=it})
        else Scaffold(
            topBar={ TopAppBar(title={Text(remoteConfig.appName,fontWeight=FontWeight.ExtraBold)},actions={
                IconButton(onClick={reload()}){Icon(Icons.Default.Refresh,"Refresh")}
                IconButton(onClick={scope.launch { repo.auth.signOut();user=null }}){Icon(Icons.Default.Logout,"Sign out")}
            }) },
            bottomBar={ NavigationBar {
                val destinations=listOfNotNull(
                    ("Home" to Icons.Default.Home),
                    if(remoteConfig.showMarket) ("Market" to Icons.Default.Storefront) else null,
                    if(remoteConfig.showStudio) ("Studio" to Icons.Default.AddBox) else null,
                    if(remoteConfig.showWallet) ("Wallet" to Icons.Default.AccountBalanceWallet) else null,
                    if(remoteConfig.showAffiliates) ("Affiliates" to Icons.Default.Link) else null,
                    if(remoteConfig.showLibrary) ("Library" to Icons.Default.FolderOpen) else null,
                    ("Account" to Icons.Default.Person)
                )
                destinations.forEach { (label,icon) ->
                    NavigationBarItem(selected=tab==label,onClick={tab=label},icon={Icon(icon,null)},label={Text(label,fontSize=10.sp)})
                }
            } }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                when(tab) {
                    "Home" -> {
                        Text("Welcome, ${user?.displayName?:user?.email?.substringBefore("@")?:"Creator"}",fontSize=24.sp,fontWeight=FontWeight.Bold)
                        Text(remoteConfig.tagline,color=Muted)
                        if(remoteConfig.announcement.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Card(colors=CardDefaults.cardColors(containerColor=Color(0xFFEAF1FF))) {
                                Text(remoteConfig.announcement,Modifier.fillMaxWidth().padding(12.dp),color=Blue,fontWeight=FontWeight.Medium)
                            }
                        }
                        if(remoteConfig.maintenanceMode) {
                            Text("Some actions may be temporarily unavailable.",color=MaterialTheme.colorScheme.error)
                        }
                        Spacer(Modifier.height(16.dp))
                        Card(shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=Color.Transparent)) {
                            Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF1769E8),Violet))).padding(20.dp)) {
                                Text("CREATOR STUDIO",color=Color.White,fontSize=11.sp)
                                Text("Build your digital business",color=Color.White,fontSize=22.sp,fontWeight=FontWeight.Bold)
                                Text("Publish products and reach customers.",color=Color.White)
                                Button(onClick={tab="Studio"}){Text("Open Studio")}
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("Your products: ${mine.size}   ·   Marketplace: ${products.size}",fontWeight=FontWeight.SemiBold)
                        Spacer(Modifier.height(12.dp))
                        Text("Popular products",fontWeight=FontWeight.Bold,fontSize=18.sp)
                        ProductList(products.filter { it.sellerUid != user!!.uid }.take(4),showBuy=true,onBuy={selectedProduct=it})
                    }
                    "Market" -> { Text("Discover",fontSize=25.sp,fontWeight=FontWeight.Bold); Text("Digital products from Kavora creators.",color=Muted); ProductList(products.filter { it.sellerUid != user!!.uid },showBuy=true,onBuy={selectedProduct=it}) }
                    "Studio" -> {
                        var show by remember { mutableStateOf(false) }
                        Row(verticalAlignment=Alignment.CenterVertically) { Text("Creator Studio",Modifier.weight(1f),fontSize=24.sp,fontWeight=FontWeight.Bold); Button(onClick={show=true}){Text("Add product")} }
                        ProductList(mine)
                        if(mine.isEmpty()) Text("Your published products will appear here.",color=Muted)
                        if(show) NewProductDialog({show=false}) { title,desc,category,price ->
                            show=false; scope.launch { loading=true; try { repo.createProduct(title,desc,category,price); notice="Product listing published."; reload() } catch(e:Exception){notice=e.message?:"Could not publish"}; loading=false }
                        }
                    }
                    "Wallet" -> WalletNative(repo,{notice=it})
                    "Affiliates" -> AffiliateScreen(repo,user!!.uid,user!!.displayName?:user!!.email?.substringBefore("@")?:"Creator",{notice=it})
                    "Library" -> LibraryScreen(repo,user!!.uid,{notice=it})
                    "Account" -> {
                        Text("Account",fontSize=25.sp,fontWeight=FontWeight.Bold)
                        Text(user?.email?:"",color=Muted)
                        Spacer(Modifier.height(20.dp))
                        ListItem(headlineContent={Text("Affiliate programme")},supportingContent={Text("Referral links, clicks and commissions")},leadingContent={Icon(Icons.Default.Link,null)},modifier=Modifier.clickable { tab="Affiliates" })
                        ListItem(headlineContent={Text("Purchased library")},supportingContent={Text("Paid products and downloads")},leadingContent={Icon(Icons.Default.FolderOpen,null)},modifier=Modifier.clickable { tab="Library" })
                        ListItem(headlineContent={Text("Wallet")},supportingContent={Text("Sales and affiliate earnings")},leadingContent={Icon(Icons.Default.AccountBalanceWallet,null)},modifier=Modifier.clickable { tab="Wallet" })
                        ListItem(headlineContent={Text("Settings")},leadingContent={Icon(Icons.Default.Settings,null)})
                    }
                }
                if(notice.isNotBlank()) TextButton(onClick={notice=""}) { Text(notice) }
            }
            selectedProduct?.let { p ->
                CheckoutDialog(p,user!!.displayName?:user!!.email?.substringBefore("@")?:"Customer",
                    user!!.email?: "",repo,{selectedProduct=null},{notice=it;reload()})
            }
        }
    }
}

@Composable
fun LoginScreen(repo:KavoraRepository,onDone:()->Unit,onError:(String)->Unit) {
    var register by remember { mutableStateOf(false) }; var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }; var pass by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }; val scope=rememberCoroutineScope()
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF080D1D),Color(0xFF172A55)))),
        contentAlignment=Alignment.Center) {
        Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Text("K",color=Color.White,fontSize=54.sp,fontWeight=FontWeight.Black)
            Text("KAVORA",color=Color.White,fontSize=27.sp,fontWeight=FontWeight.ExtraBold)
            Text("Your digital storefront",color=Color(0xFFBBC9E4))
            Spacer(Modifier.height(26.dp))
            if(register) OutlinedTextField(name,{name=it},label={Text("Full name")},modifier=Modifier.fillMaxWidth())
            OutlinedTextField(email,{email=it},label={Text("Email")},modifier=Modifier.fillMaxWidth())
            OutlinedTextField(pass,{pass=it},label={Text("Password")},visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Button(onClick={scope.launch { loading=true; try { if(register) repo.register(email,pass,name) else repo.signIn(email,pass); onDone() } catch(e:Exception){onError(e.message?:"Sign in failed")} ; loading=false }},
                enabled=!loading && email.isNotBlank() && pass.length>=6 && (!register || name.isNotBlank()),modifier=Modifier.fillMaxWidth()) {
                Text(if(loading) "Please wait…" else if(register) "Create account" else "Sign in")
            }
            TextButton(onClick={register=!register}) { Text(if(register) "Already registered? Sign in" else "Create a Kavora account",color=Color.White) }
        }
    }
}

@Composable
fun ProductList(items:List<Product>,showBuy:Boolean=false,onBuy:(Product)->Unit={}) {
    LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(vertical=10.dp)) {
        items(items) { p ->
            Card(shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth()) {
                Row(Modifier.padding(15.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome,null,tint=Blue,modifier=Modifier.size(30.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title,fontWeight=FontWeight.Bold)
                        Text("${p.category} · ${p.sellerStoreName}",fontSize=11.sp,color=Muted)
                        Text("₦${"%,.2f".format(p.priceCents/100.0)}",color=Blue,fontWeight=FontWeight.Bold)
                    }
                    if(showBuy) {
                        Button(onClick={onBuy(p)},contentPadding=PaddingValues(horizontal=12.dp)){Text("Buy")}
                    }
                }
            }
        }
    }
}

@Composable
fun CheckoutDialog(product:Product,buyerName:String,buyerEmail:String,repo:KavoraRepository,onClose:()->Unit,onMessage:(String)->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var affiliate by remember { mutableStateOf("") }
    var transactionId by remember { mutableStateOf("") }
    var checkout by remember { mutableStateOf<CheckoutInit?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=onClose,title={Text("Secure checkout")},text={
        Column(verticalArrangement=Arrangement.spacedBy(9.dp)) {
            Text(product.title,fontWeight=FontWeight.Bold)
            Text("Total: ₦${"%,.2f".format(product.priceCents/100.0)}",color=Blue,fontWeight=FontWeight.Bold)
            OutlinedTextField(affiliate,{affiliate=it},label={Text("Affiliate code (optional)")},singleLine=true,modifier=Modifier.fillMaxWidth())
            if(checkout==null) {
                Text("Continue to Flutterwave to complete your payment. Kavora will only add this purchase to your Library after the server verifies it.",fontSize=12.sp,color=Muted)
            } else {
                Text("Reference: ${checkout!!.txRef}",fontSize=11.sp)
                Text("After payment, return here and enter the Flutterwave transaction ID from the payment confirmation.",fontSize=12.sp,color=Muted)
                OutlinedTextField(transactionId,{transactionId=it},label={Text("Flutterwave transaction ID")},singleLine=true,modifier=Modifier.fillMaxWidth())
            }
            if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,fontSize=12.sp)
        }
    },confirmButton={
        if(checkout==null) Button(enabled=!busy,onClick={
            scope.launch {
                busy=true;error=""
                try {
                    val c=repo.initializeCheckout(product,buyerName,buyerEmail,affiliate)
                    if(c.mode!="live" || c.checkoutUrl.isNullOrBlank()) error="Live Flutterwave checkout is not available. Ask the app administrator to configure the payment backend."
                    else {
                        checkout=c
                        context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(c.checkoutUrl)))
                    }
                } catch(e:Exception){error=e.message?:"Could not start checkout"}
                busy=false
            }
        }) { Text(if(busy) "Starting…" else "Continue to payment") }
        else Button(enabled=!busy && transactionId.isNotBlank(),onClick={
            scope.launch {
                busy=true;error=""
                try {
                    val verifiedId=repo.verifyCheckout(checkout!!.txRef,transactionId,product)
                    repo.finalizePurchase(product,checkout!!.txRef,verifiedId,affiliate)
                    onMessage("Payment verified. ${product.title} is now in your Library.")
                    onClose()
                } catch(e:Exception){error=e.message?:"Could not verify payment"}
                busy=false
            }
        }) { Text(if(busy) "Verifying…" else "Verify & complete purchase") }
    },dismissButton={TextButton(onClick=onClose){Text("Close")}})
}

@Composable
fun AffiliateScreen(repo:KavoraRepository,uid:String,displayName:String,onMessage:(String)->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var links by remember { mutableStateOf(emptyList<AffiliateLink>()) }
    var eligible by remember { mutableStateOf(emptyList<Product>()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    suspend fun load() {
        busy=true
        try { links=repo.listAffiliateLinks(uid); eligible=repo.eligibleAffiliateProducts(uid) }
        catch(e:Exception){error=e.message?:"Could not load affiliate data"}
        busy=false
    }
    LaunchedEffect(uid) { load() }
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text("Affiliate Hub",fontSize=25.sp,fontWeight=FontWeight.Bold)
        Text("Promote eligible creators' products. Commissions are credited only after payment verification.",color=Muted,fontSize=12.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            MetricCard("Clicks",links.sumOf{it.clicks}.toString(),Modifier.weight(1f))
            MetricCard("Sales",links.sumOf{it.conversions}.toString(),Modifier.weight(1f))
            MetricCard("Earned","₦${"%,.0f".format(links.sumOf{it.earnedCents}/100.0)}",Modifier.weight(1f))
        }
        Text("Your referral links",fontWeight=FontWeight.Bold,fontSize=18.sp)
        if(links.isEmpty()) Text("You have not generated a link yet.",color=Muted)
        links.forEach { l ->
            Card {
                Column(Modifier.fillMaxWidth().padding(13.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Text(l.productTitle,fontWeight=FontWeight.Bold)
                    Text("${l.code} · ${l.commissionBps/100}% · ${l.clicks} clicks · ${l.conversions} sales",fontSize=11.sp,color=Muted)
                    Text("Earned: ₦${"%,.2f".format(l.earnedCents/100.0)}",color=Blue,fontWeight=FontWeight.SemiBold)
                    OutlinedButton(onClick={
                        val url="https://kavora.ai.studio/?product=${Uri.encode(l.productSlug)}&ref=${Uri.encode(l.code)}"
                        val clip=android.content.ClipData.newPlainText("Kavora referral link",url)
                        (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(clip)
                        Toast.makeText(context,"Referral link copied",Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Default.ContentCopy,null); Spacer(Modifier.width(6.dp)); Text("Copy referral link") }
                }
            }
        }
        Text("Open for promotion",fontWeight=FontWeight.Bold,fontSize=18.sp)
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(eligible.isEmpty()) Text("No eligible products are available yet.",color=Muted)
        eligible.forEach { p ->
            Card {
                Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.title,fontWeight=FontWeight.SemiBold)
                        Text("Commission: ${p.affiliateCommissionBps/100}% · ₦${"%,.2f".format(p.priceCents/100.0)}",fontSize=11.sp,color=Muted)
                    }
                    Button(enabled=!busy,onClick={
                        scope.launch {
                            try { repo.createAffiliateLink(uid,displayName,p); load(); onMessage("Affiliate link generated.") }
                            catch(e:Exception){error=e.message?:"Could not create affiliate link"}
                        }
                    }) { Text(if(links.any{it.productId==p.id}) "Ready" else "Generate") }
                }
            }
        }
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,fontSize=12.sp)
    }
}

@Composable
fun LibraryScreen(repo:KavoraRepository,uid:String,onMessage:(String)->Unit) {
    val context=LocalContext.current
    var orders by remember { mutableStateOf(emptyList<PurchaseOrder>()) }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(uid) {
        try { orders=repo.listLibrary(uid) } catch(e:Exception){error=e.message?:"Could not load purchases"}
        loading=false
    }
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text("Purchased Library",fontSize=25.sp,fontWeight=FontWeight.Bold)
        Text("Your verified digital purchases and available downloads.",color=Muted,fontSize=12.sp)
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(!loading && orders.isEmpty()) Text("Your paid products will appear here after checkout.",color=Muted)
        orders.forEach { order ->
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(order.productTitle,fontWeight=FontWeight.Bold)
                    Text("Paid · ${order.currency} ${"%.2f".format(order.amountCents/100.0)}",fontSize=12.sp,color=Muted)
                    if(!order.fileDownloadUrl.isNullOrBlank()) Button(onClick={
                        val url=if(order.fileDownloadUrl.startsWith("http")) order.fileDownloadUrl else "https://kavora.ai.studio${order.fileDownloadUrl}"
                        context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))
                        kotlinx.coroutines.MainScope().launch { runCatching { repo.incrementDownload(order.id) } }
                    }) { Icon(Icons.Default.Download,null); Spacer(Modifier.width(6.dp)); Text("Download ${order.fileName.ifBlank{"product"}}") }
                    else Text("Download link is not available for this purchase yet.",fontSize=11.sp,color=Muted)
                }
            }
        }
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,fontSize=12.sp)
    }
}

@Composable
fun MetricCard(label:String,value:String,modifier:Modifier=Modifier) {
    Card(modifier=modifier) { Column(Modifier.padding(11.dp)) {
        Text(label,fontSize=10.sp,color=Muted); Text(value,fontWeight=FontWeight.Bold,fontSize=18.sp)
    } }
}

@Composable
fun NewProductDialog(onClose:()->Unit,onCreate:(String,String,String,Long)->Unit) {
    var title by remember { mutableStateOf("") }; var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("E-Books") }; var price by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=onClose,title={Text("Create product")},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title,{title=it},label={Text("Product title")})
            OutlinedTextField(description,{description=it},label={Text("Description")})
            OutlinedTextField(price,{price=it},label={Text("Price in NGN")})
            var expanded by remember { mutableStateOf(false) }
            Box { OutlinedButton(onClick={expanded=true}){Text(category)}; DropdownMenu(expanded,{expanded=false}) {
                listOf("Design","E-Books","Courses","Audio","Templates","Software").forEach { DropdownMenuItem(text={Text(it)},onClick={category=it;expanded=false}) }
            } }
            Text("Upload and attach the protected product file before enabling customer downloads.",fontSize=10.sp,color=Muted)
        }
    },confirmButton={Button(onClick={onCreate(title,description,category,price.toLongOrNull()?:0)},enabled=title.isNotBlank()&&description.isNotBlank()&&(price.toLongOrNull()?:0)>0){Text("Publish")}},
        dismissButton={TextButton(onClick=onClose){Text("Cancel")}})
}

@Composable
fun WalletNative(repo:KavoraRepository,onMessage:(String)->Unit) {
    var banks by remember { mutableStateOf(emptyList<Bank>()) }; var bank by remember { mutableStateOf<Bank?>(null) }
    var number by remember { mutableStateOf("") }; var amount by remember { mutableStateOf("") }
    var verified by remember { mutableStateOf<BankVerification?>(null) }; var expanded by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    LaunchedEffect(Unit) { try { banks=repo.banks() } catch(e:Exception){onMessage(e.message?:"Could not load banks")} }
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("Wallet & withdrawals",fontSize=24.sp,fontWeight=FontWeight.Bold)
        Text("Select a Nigerian bank and verify your account name.",color=Muted)
        Box { OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()){Text(bank?.name?:"Choose bank")}
            DropdownMenu(expanded,{expanded=false},modifier=Modifier.heightIn(max=320.dp)){banks.forEach { DropdownMenuItem(text={Text(it.name)},onClick={bank=it;verified=null;expanded=false}) }} }
        OutlinedTextField(number,{number=it.filter(Char::isDigit).take(10)},label={Text("10-digit account number")},modifier=Modifier.fillMaxWidth())
        Button(onClick={scope.launch { try { val b=bank?:error("Choose a bank."); verified=repo.verifyBank(b.code,number); onMessage("Verified: ${verified?.accountName}") } catch(e:Exception){onMessage(e.message?:"Verification failed")} }},
            enabled=number.length==10 && bank!=null,modifier=Modifier.fillMaxWidth()){Text("Verify account")}
        verified?.let { v ->
            Text("Verified account holder: ${v.accountName}",fontWeight=FontWeight.Bold,color=Color(0xFF16865A))
            Button(onClick={scope.launch { try { repo.saveBank(v); onMessage("Verified bank account saved.") } catch(e:Exception){onMessage(e.message?:"Could not save bank")} }},modifier=Modifier.fillMaxWidth()){Text("Save bank account")}
        }
        OutlinedTextField(amount,{amount=it.filter(Char::isDigit)},label={Text("Withdrawal amount (NGN)")},modifier=Modifier.fillMaxWidth())
        Button(onClick={scope.launch { try { repo.requestWithdrawal(amount.toLongOrNull()?:0); onMessage("Withdrawal request submitted for review.") } catch(e:Exception){onMessage(e.message?:"Withdrawal request failed")} }},
            enabled=verified!=null,modifier=Modifier.fillMaxWidth()){Text("Request withdrawal")}
        Text("Requests remain pending until the backend administrator processes them.",fontSize=11.sp,color=Muted)
    }
}