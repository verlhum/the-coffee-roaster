package com.example.coffeeroaster

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.ui.navigation.TheCoffeeRoasterApp
import com.example.coffeeroaster.ui.screens.beans.BeanCard
import com.example.coffeeroaster.ui.screens.roast.IdleRoastLauncherCard
import com.example.coffeeroaster.ui.theme.TheCoffeeRoasterTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TheCoffeeRoasterTheme {
                TheCoffeeRoasterApp()
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun BeanCardPreview() {
    TheCoffeeRoasterTheme {
        BeanCard(
            bean = CoffeeBeanEntity(
                id = 1,
                name = "Ethiopia Yirgacheffe G1",
                brandSupplier = "Sweet Maria's",
                country = "Ethiopia",
                region = "Yirgacheffe",
                processMethod = "Washed",
                notes = "Floral jasmine and citrus acidity",
                isFavorite = true
            ),
            onClick = {},
            onFavoriteToggle = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun IdleRoastLauncherPreview() {
    TheCoffeeRoasterTheme {
        IdleRoastLauncherCard(onStartNewRoast = {})
    }
}
