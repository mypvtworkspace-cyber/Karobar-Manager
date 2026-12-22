package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.ui.graphics.vector.ImageVector

sealed class AppRoute(val route: String) {
    data object Home : AppRoute("home")
    data object SalesPos : AppRoute("sales_pos")
    data object Products : AppRoute("products")
    data object CustomersKhata : AppRoute("customers_khata")
    data object MoreHub : AppRoute("more_hub")
    data object PurchasesReports : AppRoute("purchases_reports")
    data object DiscoverWholesalers : AppRoute("discover_wholesalers")
    data object BestWholesalers : AppRoute("best_wholesalers")
    data object CustomerInsights : AppRoute("customer_insights")
    data object AiAdvisor : AppRoute("ai_advisor")
    data object AdvertiseWithUs : AppRoute("advertise_with_us")
    data object ContactOwner : AppRoute("contact_owner")
    data object GoogleBackup : AppRoute("google_backup")
    data object OwnerControlCenter : AppRoute("owner_control_center")
    data object WelcomeOnboarding : AppRoute("welcome_onboarding")
    data object MessagesInbox : AppRoute("messages_inbox")
    data object MyProfile : AppRoute("my_profile")
}

data class TopTabItem(
    val route: AppRoute,
    val labelResKey: String,
    val icon: ImageVector,
    val testTag: String
)

val PrimaryNavTabs = listOf(
    TopTabItem(AppRoute.Home, "home", Icons.Filled.Dashboard, "nav_home"),
    TopTabItem(AppRoute.SalesPos, "sales", Icons.Filled.PointOfSale, "nav_sales"),
    TopTabItem(AppRoute.Products, "products", Icons.Filled.Inventory2, "nav_products"),
    TopTabItem(AppRoute.CustomersKhata, "customers", Icons.Filled.People, "nav_customers"),
    TopTabItem(AppRoute.MoreHub, "more", Icons.Filled.GridView, "nav_more")
)
