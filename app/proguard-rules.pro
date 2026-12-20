# Keep @Keep annotated Firestore data models and constructors
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers @androidx.annotation.Keep class * { *; }

# Firestore & Firebase AI Logic safety
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
