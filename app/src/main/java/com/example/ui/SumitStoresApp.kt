package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.signOutOwner
import com.example.data.BillingLedgerRepository
import com.example.data.StoreRepository
import com.example.data.UiState
import com.example.ui.components.AuthScreen
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FeedbackToastBanner
import com.example.ui.screens.AllBillsScreen
import com.example.ui.screens.BillingScreen
import com.example.ui.screens.CustomerLedgerScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.PaymentsScreen
import com.example.ui.screens.ProductsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.MintContainer
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

enum class AppDestination(val title: String, val shortLabel: String, val icon: ImageVector) {
    DASHBOARD("Sumit Stores Dashboard", "Home", Icons.Default.Dashboard),
    NEW_BILL("Create Wholesale Bill", "New Bill", Icons.Default.AddShoppingCart),
    CUSTOMERS("Customers", "Customers", Icons.Default.Groups),
    PRODUCTS("Products Catalogue", "Products", Icons.Default.ShoppingBag),
    INVENTORY("Inventory Management", "Inventory", Icons.Default.Inventory2),
    ALL_BILLS("All Bills & Invoices", "Bills", Icons.Default.ReceiptLong),
    PAYMENTS("Payments & UPI QR", "Payments", Icons.Default.Payments),
    CUSTOMER_LEDGER("Customer Account Ledger", "Ledger", Icons.Default.AccountBalance),
    REPORTS("Reports & Profit Analytics", "Reports", Icons.Default.Assessment),
    SETTINGS("Business Settings", "Settings", Icons.Default.Settings)
}

@Composable
fun SumitStoresRoot(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        val uid = user.uid
        val ownerEmail = user.email ?: "Authorized Owner"
        androidx.compose.runtime.key(uid) {
            val viewModel: SumitStoresViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        SumitStoresViewModel(
                            storeRepo = StoreRepository(db, auth),
                            billingRepo = BillingLedgerRepository(db, auth),
                            currentUserId = uid
                        )
                    }
                }
            )
            SumitStoresAppShell(
                viewModel = viewModel,
                ownerEmail = ownerEmail,
                onSignOut = {
                    signOutOwner(credentialManager, scope)
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SumitStoresAppShell(
    viewModel: SumitStoresViewModel,
    ownerEmail: String,
    onSignOut: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val billDraft by viewModel.billDraft.collectAsStateWithLifecycle()
    val lastSavedInvoice by viewModel.lastSavedInvoice.collectAsStateWithLifecycle()
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()

    var currentDest by remember { mutableStateOf(AppDestination.DASHBOARD) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var openCustomerAddTrigger by remember { mutableStateOf(false) }
    var openProductAddTrigger by remember { mutableStateOf(false) }
    var openPaymentRecordTrigger by remember { mutableStateOf(false) }
    var ledgerCustomerId by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = currentDest != AppDestination.DASHBOARD) {
        currentDest = AppDestination.DASHBOARD
    }

    LaunchedEffect(feedback?.id) {
        if (feedback != null) {
            delay(3500)
            viewModel.clearFeedback()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = currentDest.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        if (currentDest != AppDestination.DASHBOARD && !isWide) {
                            IconButton(onClick = { currentDest = AppDestination.DASHBOARD }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Dashboard")
                            }
                        }
                    },
                    actions = {
                        if (!isWide) {
                            IconButton(
                                onClick = { showMoreSheet = true },
                                modifier = Modifier.testTag("more_menu_button")
                            ) {
                                Icon(Icons.Default.Menu, contentDescription = "All Sections Menu")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ForestDeep,
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White
                    )
                )
            },
            bottomBar = {
                if (!isWide) {
                    val primaryTabs = listOf(
                        AppDestination.DASHBOARD,
                        AppDestination.NEW_BILL,
                        AppDestination.CUSTOMERS,
                        AppDestination.PRODUCTS
                    )
                    NavigationBar {
                        primaryTabs.forEach { dest ->
                            NavigationBarItem(
                                selected = currentDest == dest,
                                onClick = {
                                    openCustomerAddTrigger = false
                                    openProductAddTrigger = false
                                    openPaymentRecordTrigger = false
                                    currentDest = dest
                                },
                                icon = { Icon(dest.icon, contentDescription = dest.shortLabel) },
                                label = { Text(dest.shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                            )
                        }
                        NavigationBarItem(
                            selected = currentDest !in primaryTabs,
                            onClick = { showMoreSheet = true },
                            icon = { Icon(Icons.Default.Menu, contentDescription = "More") },
                            label = { Text("More") },
                            modifier = Modifier.testTag("nav_more")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWide) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState())
                    ) {
                        Spacer(Modifier.height(8.dp))
                        AppDestination.entries.forEach { dest ->
                            NavigationRailItem(
                                selected = currentDest == dest,
                                onClick = {
                                    openCustomerAddTrigger = false
                                    openProductAddTrigger = false
                                    openPaymentRecordTrigger = false
                                    currentDest = dest
                                },
                                icon = { Icon(dest.icon, contentDescription = dest.shortLabel) },
                                label = { Text(dest.shortLabel, maxLines = 1) },
                                modifier = Modifier.testTag("rail_${dest.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.fillMaxSize().widthIn(max = 1000.dp)) {
                        when (val state = uiState) {
                            UiState.Loading -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator(color = ForestDeep)
                                        Spacer(Modifier.height(12.dp))
                                        Text("Loading Sumit Stores workspace...", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                            is UiState.Error -> {
                                Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                                    EmptyStateCard(
                                        icon = Icons.Default.Dashboard,
                                        title = "Unable to Sync Store Data",
                                        message = state.message
                                    )
                                }
                            }
                            is UiState.Success -> {
                                val snapshot = state.data
                                when (currentDest) {
                                    AppDestination.DASHBOARD -> DashboardScreen(
                                        snapshot = snapshot,
                                        onCreateNewBill = {
                                            viewModel.resetBillDraft()
                                            currentDest = AppDestination.NEW_BILL
                                        },
                                        onAddCustomer = {
                                            openCustomerAddTrigger = true
                                            currentDest = AppDestination.CUSTOMERS
                                        },
                                        onAddProduct = {
                                            openProductAddTrigger = true
                                            currentDest = AppDestination.PRODUCTS
                                        },
                                        onRecordPayment = {
                                            openPaymentRecordTrigger = true
                                            currentDest = AppDestination.PAYMENTS
                                        },
                                        onViewPendingPayments = {
                                            openPaymentRecordTrigger = false
                                            currentDest = AppDestination.PAYMENTS
                                        },
                                        onViewReports = { currentDest = AppDestination.REPORTS },
                                        onViewAllBills = { currentDest = AppDestination.ALL_BILLS },
                                        onViewInventory = { currentDest = AppDestination.INVENTORY }
                                    )
                                    AppDestination.NEW_BILL -> BillingScreen(
                                        snapshot = snapshot,
                                        draft = billDraft,
                                        lastSavedInvoice = lastSavedInvoice,
                                        isMutating = isMutating,
                                        viewModel = viewModel,
                                        onDismissSavedInvoice = { viewModel.clearLastSavedInvoice() }
                                    )
                                    AppDestination.CUSTOMERS -> CustomersScreen(
                                        snapshot = snapshot,
                                        viewModel = viewModel,
                                        openAddDialogInitially = openCustomerAddTrigger,
                                        onCreateBillForCustomer = { cust ->
                                            viewModel.resetBillDraft(cust.id, snapshot)
                                            currentDest = AppDestination.NEW_BILL
                                        },
                                        onCopyBillToNew = { inv ->
                                            viewModel.copyPreviousBillIntoNewDraft(inv, snapshot)
                                            currentDest = AppDestination.NEW_BILL
                                        },
                                        onOpenLedgerForCustomer = { custId ->
                                            ledgerCustomerId = custId
                                            currentDest = AppDestination.CUSTOMER_LEDGER
                                        }
                                    )
                                    AppDestination.PRODUCTS -> ProductsScreen(
                                        snapshot = snapshot,
                                        viewModel = viewModel,
                                        openAddDialogInitially = openProductAddTrigger
                                    )
                                    AppDestination.INVENTORY -> InventoryScreen(
                                        snapshot = snapshot,
                                        viewModel = viewModel
                                    )
                                    AppDestination.ALL_BILLS -> AllBillsScreen(
                                        snapshot = snapshot,
                                        viewModel = viewModel,
                                        onEditInvoice = { inv ->
                                            viewModel.loadInvoiceForEdit(inv, snapshot)
                                            currentDest = AppDestination.NEW_BILL
                                        },
                                        onCopyInvoice = { inv ->
                                            viewModel.copyPreviousBillIntoNewDraft(inv, snapshot)
                                            currentDest = AppDestination.NEW_BILL
                                        },
                                        onGoToNewBill = {
                                            viewModel.resetBillDraft()
                                            currentDest = AppDestination.NEW_BILL
                                        }
                                    )
                                    AppDestination.PAYMENTS -> PaymentsScreen(
                                        snapshot = snapshot,
                                        viewModel = viewModel,
                                        openRecordModalInitially = openPaymentRecordTrigger
                                    )
                                    AppDestination.CUSTOMER_LEDGER -> CustomerLedgerScreen(
                                        snapshot = snapshot,
                                        viewModel = viewModel,
                                        initialCustomerId = ledgerCustomerId
                                    )
                                    AppDestination.REPORTS -> ReportsScreen(snapshot = snapshot)
                                    AppDestination.SETTINGS -> SettingsScreen(
                                        snapshot = snapshot,
                                        ownerEmail = ownerEmail,
                                        viewModel = viewModel,
                                        onSignOut = onSignOut
                                    )
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = feedback != null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) {
                            feedback?.let {
                                FeedbackToastBanner(text = it.text, isError = it.isError)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMoreSheet) {
        ModalBottomSheet(onDismissRequest = { showMoreSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "SUMIT STORES NAVIGATION",
                    style = MaterialTheme.typography.labelLarge,
                    color = ForestDeep,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                AppDestination.entries.forEach { dest ->
                    val selected = currentDest == dest
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                openCustomerAddTrigger = false
                                openProductAddTrigger = false
                                openPaymentRecordTrigger = false
                                currentDest = dest
                                showMoreSheet = false
                            },
                        color = if (selected) MintContainer else Color.Transparent,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                dest.icon,
                                contentDescription = dest.title,
                                tint = if (selected) ForestDeep else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = dest.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) ForestDeep else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
