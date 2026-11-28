# Regras do R8 para a build de release (isMinifyEnabled = true).
#
# Room, WorkManager, Compose, ML Kit e o kotlinx.serialization trazem as
# próprias regras nas bibliotecas. As daqui são o que é só nosso — e todas
# protegem o formato dos pacotes de sincronização, que o iPad também lê.

# kotlinx.serialization: os serializers gerados para as classes do protocolo
# (sync/SyncProtocol.kt e as respostas do relay) são achados por reflexão pelo
# nome da classe. Se o R8 os renomear ou remover, a sincronização quebra em
# release e funciona em debug — o pior tipo de bug.
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class com.tatarana.justpencilit.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.tatarana.justpencilit.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.tatarana.justpencilit.**$$serializer { *; }

# Os nomes dos campos viram as chaves do JSON trocado com o iPad: nunca renomear.
-keepclassmembers @kotlinx.serialization.Serializable class com.tatarana.justpencilit.** {
    <fields>;
}

# Os nomes dos enums vão pro banco (SyncState pelo nome; os outros pelo valor
# cru, mas manter tudo é mais simples que lembrar qual é qual).
-keepclassmembers enum com.tatarana.justpencilit.** { *; }

# Stack traces legíveis no Play Console (com o mapping.txt enviado junto).
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
