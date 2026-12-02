package com.example.cargo.db.fb

import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException

class UsernameAlreadyTakenException : Exception("Esse nome de usuário já está em uso.")

class ReportAlreadyExistsException : Exception("Já existe um relato neste local.")

class ReportCooldownException(minutes: Int) :
    Exception("Aguarde cerca de $minutes min para fazer outro relato.")

fun readableError(error: Throwable?): String {
    if (error == null) return "Não foi possível concluir a operação."
    if (error is UsernameAlreadyTakenException || error.cause is UsernameAlreadyTakenException) {
        return "Esse nome de usuário já está em uso."
    }
    val reportError = generateSequence(error) { it.cause }
        .firstOrNull { it is ReportAlreadyExistsException || it is ReportCooldownException }
    if (reportError != null) return reportError.message ?: "Não foi possível enviar o relato."
    return when (error) {
        is FirebaseAuthWeakPasswordException -> "A senha precisa ter pelo menos 6 caracteres."
        is FirebaseAuthUserCollisionException -> "Este e-mail já possui uma conta."
        is FirebaseAuthInvalidCredentialsException -> "E-mail ou senha inválidos."
        is FirebaseFirestoreException -> when (error.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Acesso negado pelo Firestore. Confira se as regras atualizadas foram publicadas."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Não foi possível conectar ao Firestore. Verifique sua internet."
            else -> "Falha no banco de dados: ${error.localizedMessage ?: error.code.name}"
        }
        else -> error.localizedMessage ?: "Não foi possível concluir a operação."
    }
}
