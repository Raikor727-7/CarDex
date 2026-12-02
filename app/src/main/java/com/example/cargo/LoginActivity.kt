package com.example.cargo

import android.app.Activity
import android.content.Intent
import android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cargo.db.fb.readableError
import com.example.cargo.ui.theme.CarDexTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class LoginActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            CarDexTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    LoginPage(
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun LoginPage(modifier: Modifier = Modifier) {
    var email by rememberSaveable {
        mutableStateOf("")
    }

    var password by rememberSaveable {
        mutableStateOf("")
    }

    val activity = LocalActivity.current as Activity

    // Sessão já existente: o CarDexApp está abrindo a tela principal, então não mostra o formulário.
    val alreadySignedIn = remember { Firebase.auth.currentUser != null }

    if (alreadySignedIn) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),

        verticalArrangement = Arrangement.Center,

        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "CarDex",
            fontSize = 32.sp
        )

        Text(
            text = "Entre na sua conta",
            fontSize = 18.sp
        )

        Spacer(
            modifier = Modifier.height(24.dp)
        )

        OutlinedTextField(
            value = email,

            onValueChange = {
                email = it
            },

            label = {
                Text("E-mail")
            },

            modifier = Modifier.fillMaxWidth(),

            singleLine = true,

            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
        )

        Spacer(
            modifier = Modifier.height(12.dp)
        )

        OutlinedTextField(
            value = password,

            onValueChange = {
                password = it
            },

            label = {
                Text("Senha")
            },

            modifier = Modifier.fillMaxWidth(),

            singleLine = true,

            visualTransformation = PasswordVisualTransformation()
        )

        Spacer(
            modifier = Modifier.height(16.dp)
        )

        Button(
            onClick = {
                Firebase.auth.signInWithEmailAndPassword(email.trim(), password)
                    .addOnCompleteListener(activity) { task ->
                        // Em caso de sucesso o CarDexApp percebe o login e abre a MainActivity.
                        if (!task.isSuccessful) {
                            Toast.makeText(
                                activity,
                                readableError(task.exception),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
            },

            enabled = email.isNotEmpty() && password.isNotEmpty(),

            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Entrar")
        }

        TextButton(
            onClick = {
                Firebase.auth.sendPasswordResetEmail(email.trim())
                    .addOnCompleteListener(activity) { task ->
                        val message = if (task.isSuccessful) {
                            "Enviamos um link de recuperação para seu e-mail."
                        } else {
                            readableError(task.exception)
                        }
                        Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
                    }
            },

            enabled = email.isNotEmpty()
        ) {
            Text("Esqueci minha senha")
        }

        TextButton(
            onClick = {
                activity.startActivity(
                    Intent(activity, RegisterActivity::class.java).setFlags(FLAG_ACTIVITY_SINGLE_TOP)
                )
            },

            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Criar conta")
        }
    }
}
