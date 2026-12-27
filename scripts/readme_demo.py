from pathlib import Path
src=Path("app/src/main/kotlin/com/grizzlylog/app/AppIntro.kt")
s=src.read_text().replace("import androidx.activity.compose.BackHandler","import androidx.activity.compose.BackHandler\nimport androidx.compose.foundation.clickable")
s=s.replace("var planAdded by rememberSaveable { mutableStateOf(false) }","var planAdded by rememberSaveable { mutableStateOf(true) }\n    var showWorkout by remember { mutableStateOf(false) }")
start=s.index("                    AppIntroStep.TRAINING->TrainingWeekScreen")
s=s[:start]+"""                    AppIntroStep.TRAINING->if(showWorkout) {
                        val plan=demo.plans.last()
                        WorkoutScreen(plan,demo.fresh(plan),emptyMap(),emptyMap(),false,false,
                            {},{_,_->},{_,_->},{},{_,_->},{},{},{},{},{},
                            priorActuals=sessions.first().sets.mapValues { it.value.actual })
                    } else """+s[s.index('TrainingWeekScreen',start):]
s=s[:s.index('        AppIntroOverlay(guide')]+"""        Box(Modifier.fillMaxSize().clickable {
            if(step==AppIntroStep.TRAINING && !showWorkout) showWorkout=true else advance()
        })
    }
    }
}
"""
src.write_text(s)
