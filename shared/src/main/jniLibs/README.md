# Precompiled Native Shared Libraries (`.so`)

Place your precompiled `libaya_engine.so` files in ABI-specific subdirectories here:

```text
jniLibs/
├── arm64-v8a/
│   └── libaya_engine.so
└── x86_64/
    └── libaya_engine.so
```

When building `:app`, Gradle automatically packages these `.so` libraries into the APK/AAB and loads them at runtime.
