# Ofuscar el código solo estorbaría al leer errores y a lo que se busca por nombre.
-dontobfuscate

# Lo lanza app_process por su nombre; nada en la app lo llama.
-keep class cl.jose94d.joyconlateral.PadServerMain { public static void main(java.lang.String[]); }

# Buscan clases por reflexión o JNI.
-keep class android.sun.** { *; }
-keep class io.github.muntashirakon.crypto.** { *; }
-dontwarn android.sun.**
-dontwarn org.conscrypt.**
