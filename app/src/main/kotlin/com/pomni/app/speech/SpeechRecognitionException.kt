package com.pomni.app.speech

class SpeechRecognitionException(val code: Int) : Exception("Speech recognition error: $code")
