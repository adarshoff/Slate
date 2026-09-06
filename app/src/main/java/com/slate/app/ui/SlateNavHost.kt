package com.slate.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.navDeepLink
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.slate.app.SlateApp
import com.slate.app.ai.Agent
import com.slate.app.ui.screens.AgentWorkspaceScreen
import com.slate.app.ui.screens.HomeScreen
import com.slate.app.ui.screens.LearningPathScreen
import com.slate.app.ui.screens.ProgressScreen
import com.slate.app.ui.screens.SettingsScreen
import com.slate.app.ui.screens.SnapToGradeScreen
import com.slate.app.ui.screens.WelcomeScreen
import com.slate.app.ui.screens.agents.ARScreen
import com.slate.app.ui.screens.agents.AudioAssessmentScreen
import com.slate.app.ui.screens.agents.ClassTrendsScreen
import com.slate.app.ui.screens.agents.DiagnosticScreen
import com.slate.app.ui.screens.agents.DifferentiatedScreen
import com.slate.app.ui.screens.agents.GamifiedQuizScreen
import com.slate.app.ui.screens.agents.HyperLocalScreen
import com.slate.app.ui.screens.agents.KnowledgeBaseScreen
import com.slate.app.ui.screens.agents.LessonPlannerScreen
import com.slate.app.ui.screens.agents.NarratedExplainerScreen
import com.slate.app.ui.screens.agents.ResourceScreen
import com.slate.app.ui.screens.agents.TutorScreen
import com.slate.app.ui.screens.agents.VisualAidsScreen

object Routes {
    const val WELCOME = "welcome"
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val PROGRESS = "progress"
    const val PATH = "path"
    const val AGENT = "agent/{agent}"
    fun agent(agent: Agent) = "agent/${agent.name}"
}

@Composable
fun SlateNavHost() {
    val nav = rememberNavController()
    val back: () -> Unit = { nav.popBackStack() }
    val app = LocalContext.current.applicationContext as SlateApp
    val start = remember { if (app.session.isSignedIn) Routes.HOME else Routes.WELCOME }

    NavHost(navController = nav, startDestination = start) {
        composable(Routes.WELCOME) {
            WelcomeScreen(
                onDone = {
                    nav.navigate(Routes.HOME) {
                        popUpTo(Routes.WELCOME) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.HOME) {
            HomeScreen(
                onOpen = { nav.navigate(Routes.agent(it)) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
                onProgress = { nav.navigate(Routes.PROGRESS) },
                onPath = { nav.navigate(Routes.PATH) },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = back,
                onSignOut = {
                    app.session.signOut()
                    nav.navigate(Routes.WELCOME) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.PROGRESS) { ProgressScreen(onBack = back) }
        composable(Routes.PATH) {
            LearningPathScreen(
                onBack = back,
                onPractice = {
                    nav.popBackStack()
                    nav.navigate(Routes.agent(Agent.ASSESSMENT))
                },
            )
        }
        composable(
            Routes.AGENT,
            deepLinks = listOf(navDeepLink { uriPattern = "slate://agent/{agent}" }),
        ) { entry ->
            val agent = runCatching {
                Agent.valueOf(entry.arguments?.getString("agent") ?: Agent.TUTOR.name)
            }.getOrDefault(Agent.TUTOR)
            when (agent) {
                Agent.CONTENT -> HyperLocalScreen(onBack = back)
                Agent.DIFFERENTIATION -> DifferentiatedScreen(onBack = back)
                Agent.ASSESSMENT -> GamifiedQuizScreen(onBack = back)
                Agent.GRADING -> SnapToGradeScreen(onBack = back)
                Agent.PLANNER -> LessonPlannerScreen(onBack = back)
                Agent.VISUAL_AIDS -> VisualAidsScreen(onBack = back)
                Agent.AR -> ARScreen(onBack = back)
                Agent.DIAGNOSTIC -> DiagnosticScreen(onBack = back)
                Agent.READING -> AudioAssessmentScreen(onBack = back)
                Agent.KNOWLEDGE -> KnowledgeBaseScreen(onBack = back)
                Agent.ANALYTICS -> ClassTrendsScreen(onBack = back)
                Agent.NARRATION -> NarratedExplainerScreen(onBack = back)
                Agent.RESOURCES -> ResourceScreen(onBack = back)
                Agent.TUTOR -> TutorScreen(onBack = back)
                else -> AgentWorkspaceScreen(agent = agent, onBack = back)
            }
        }
    }
}
