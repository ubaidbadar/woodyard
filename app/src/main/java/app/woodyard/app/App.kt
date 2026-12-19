package app.woodyard.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import app.woodyard.feature.auth.CreateAccountScreen
import app.woodyard.feature.auth.ForgotPasswordScreen
import app.woodyard.feature.auth.IntroScreen
import app.woodyard.feature.auth.LoginScreen
import app.woodyard.feature.auth.RecoveryCodeScreen
import app.woodyard.feature.auth.ResetPasswordScreen
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.navigation.rememberRouter
import app.woodyard.platform.SystemBackHandler
import app.woodyard.ui.overlay.PortalHost
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WoodYardTheme

/** The whole app: theme, services, router and the portal for sheets. */
@Composable
fun WoodYardApp(services: Services, start: Route = Route.Intro, router: Router = rememberRouter(start)) {
    CompositionLocalProvider(LocalServices provides services, LocalRouter provides router) {
        WoodYardTheme {
            PortalHost {
                SystemBackHandler(router.canGoBack, router::back)
                AnimatedContent(
                    router.current,
                    Modifier.fillMaxSize().background(Wy.Page),
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                    label = "screen",
                ) { route -> ScreenFor(route) }
            }
        }
    }
}

/** Route → screen. Each screen loads its own data with `useLive` / `useQuery`. */
@Composable
fun ScreenFor(route: Route) {
    when (route) {
        Route.Intro -> IntroScreen()
        Route.Login -> LoginScreen()
        Route.CreateAccount -> CreateAccountScreen()
        is Route.RecoveryCode -> RecoveryCodeScreen(route.code)
        Route.ForgotPassword -> ForgotPasswordScreen()
        is Route.ResetPassword -> ResetPasswordScreen(route.username, route.code)
        else -> Box(Modifier.fillMaxSize())
    }
}
