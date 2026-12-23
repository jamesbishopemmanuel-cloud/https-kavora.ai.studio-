package com.kavora.app

import android.os.Bundle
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
    var notice by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    fun reload() { scope.launch { loading=true; try { products=repo.products(); user?.let { mine=repo.myProducts(it.uid) } } catch(e:Exception){notice=e.message?:"Could not load data"}; loading=false } }
    LaunchedEffect(user?.uid) { if(user!=null) reload() }
    MaterialTheme(colorScheme=lightColorScheme(primary=Blue,background=Color(0xFFF5F7FC),surface=Color.White)) {
        if(user==null) LoginScreen(repo,{user=repo.auth.currentUser;tab="Home"},{notice=it})
        else Scaffold(
            topBar={ TopAppBar(title={Text("Kavora",fontWeight=FontWeight.ExtraBold)},actions={
                IconButton(onClick={reload()}){Icon(Icons.Default.Refresh,"Refresh")}
                IconButton(onClick={scope.launch { repo.auth.signOut();user=null }}){Icon(Icons.Default.Logout,"Sign out")}
            }) },
            bottomBar={ NavigationBar {
                listOf("Home" to Icons.Default.Home,"Market" to Icons.Default.Storefront,"Studio" to Icons.Default.AddBox,"Wallet" to Icons.Default.AccountBalanceWallet,"Account" to Icons.Default.Person).forEach { (label,icon) ->
                    NavigationBarItem(selected=tab==label,onClick={tab=label},icon={Icon(icon,null)},label={Text(label,fontSize=10.sp)})
                }
            } }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                when(tab) {
                    "Home" -> {
                        Text("Welcome, ${user?.displayName?:user?.email?.substringBefore("@")?:"Creator"}",fontSize=24.sp,fontWeight=FontWeight.Bold)
                        Text("Your digital storefront. Create, sell, and grow.",color=Muted)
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
                        ProductList(products.take(4))
                    }
                    "Market" -> { Text("Discover",fontSize=25.sp,fontWeight=FontWeight.Bold); Text("Digital products from Kavora creators.",color=Muted); ProductList(products) }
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
                    "Account" -> {
                        Text("Account",fontSize=25.sp,fontWeight=FontWeight.Bold)
                        Text(user?.email?:"",color=Muted)
                        Spacer(Modifier.height(20.dp))
                        ListItem(headlineContent={Text("Affiliate programme")},supportingContent={Text("Referral links and commission tracking")},leadingContent={Icon(Icons.Default.Link,null)})
                        ListItem(headlineContent={Text("Purchased library")},supportingContent={Text("Your purchased digital downloads")},leadingContent={Icon(Icons.Default.FolderOpen,null)})
                        ListItem(headlineContent={Text("Settings")},leadingContent={Icon(Icons.Default.Settings,null)})
                    }
                }
                if(notice.isNotBlank()) TextButton(onClick={notice=""}) { Text(notice) }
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
fun ProductList(items:List<Product>) {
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
                }
            }
        }
    }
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
            Text("This build publishes product details. Secure file upload must be connected before selling downloads.",fontSize=10.sp,color=Muted)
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
