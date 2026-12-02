package app.homemeters.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homemeters.android.AppModel

/** Login / registration screen (mirrors the web showLogin). */
@Composable
fun LoginScreen(model: AppModel, dark: Boolean) {
    var regMode by rememberSaveable { mutableStateOf(false) }
    var login by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val plate = if (dark) C.dPlate else C.plate
    val ink = if (dark) C.dPlateInk else C.plateInk
    val mute = if (dark) C.dPlateMute else C.plateMute
    val bad = if (dark) C.dBad else C.bad

    // The card rises into place on first show.
    val reduced = rememberReducedMotion()
    val appear = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(motionMs(reduced, 620), easing = AppEase)) }

    Column(
        Modifier
            .fillMaxSize()
            .background(if (dark) C.dPage else C.concrete)
            .verticalScroll(rememberScrollState())
            .padding(top = 60.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = appear.value
                    translationY = (1f - appear.value) * 24.dp.toPx()
                }
                .background(plate, RoundedCornerShape(8.dp))
                .padding(20.dp),
        ) {
            Text(
                if (regMode) "Регистрация" else "Вход",
                color = ink,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Box(Modifier.height(16.dp))

            OutlinedTextField(
                value = login,
                onValueChange = { login = it; error = null },
                label = { Text("Логин") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors(dark),
            )
            Box(Modifier.height(12.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; error = null },
                label = { Text("Пароль") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors(dark),
            )
            if (error != null) {
                Box(Modifier.height(8.dp))
                Text(error!!, color = bad, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
            } else {
                Box(Modifier.height(8.dp))
                Text(
                    if (regMode) {
                        "Логин — 3–64 символа: буквы, цифры, точка, дефис, @ или +. Пароль — от 6 знаков."
                    } else {
                        "На этом устройстве вход сохранится."
                    },
                    color = mute,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                )
            }
            Box(Modifier.height(16.dp))
            Button(
                onClick = {
                    busy = true
                    error = null
                    val done: (String?) -> Unit = {
                        busy = false
                        if (it != null) error = it
                    }
                    if (regMode) model.register(login.trim(), password, done) else model.login(login.trim(), password, done)
                },
                enabled = !busy && login.isNotBlank() && password.isNotBlank(),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = plate),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(color = plate, strokeWidth = 2.dp, modifier = Modifier.height(22.dp))
                } else {
                    Text(if (regMode) "Создать аккаунт" else "Войти", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Box(Modifier.height(8.dp))
            GhostButton(
                text = "Демо-аккаунт",
                dark = dark,
                onClick = { model.enterDemo() },
                modifier = Modifier.fillMaxWidth(),
            )
            Box(Modifier.height(6.dp))
            Text(
                "Примерные данные за год. Ничего не отправляется на сервер и не сохраняется.",
                color = mute,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Box(Modifier.height(12.dp))
            GhostButton(
                text = "Продолжить без аккаунта",
                dark = dark,
                onClick = { model.enterLocal() },
                modifier = Modifier.fillMaxWidth(),
            )
            Box(Modifier.height(6.dp))
            Text(
                "Данные хранятся на этом телефоне. Когда создадите аккаунт или войдёте, они перенесутся на сервер.",
                color = mute,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Box(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = { regMode = !regMode; error = null }) {
                    Text(
                        if (regMode) "У меня уже есть аккаунт" else "Создать аккаунт",
                        color = ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun fieldColors(dark: Boolean) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = if (dark) C.dPlateInk else C.plateInk,
    unfocusedTextColor = if (dark) C.dPlateInk else C.plateInk,
    cursorColor = if (dark) C.dPlateInk else C.plateInk,
    focusedBorderColor = if (dark) C.dPlateInk else C.plateInk,
    unfocusedBorderColor = if (dark) C.dPlateLine else C.plateLine,
    focusedLabelColor = if (dark) C.dPlateMute else C.plateMute,
    unfocusedLabelColor = if (dark) C.dPlateMute else C.plateMute,
)
