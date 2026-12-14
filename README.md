# Otium Audio

## العربية

مشغل ملفات صوت محلية لأندرويد. التطبيق مكتوب بالكامل بلغة Kotlin وJetpack Compose، ويستخدم Media3 للتشغيل وخدمة وسائط في الخلفية، مع محرك معالجة صوتية (DSP) خالص بـ Kotlin.

### الموجود في المستودع

- عرض المقاطع والألبومات والفنانين والمجلدات من مكتبة الجهاز، مع البحث والفرز وتحديث المكتبة عند تغير ملفات الوسائط.
- تشغيل في الخلفية مع إشعار وتحكم بالوسائط، وطابور تشغيل، وسرعة تشغيل قابلة للتغيير، ومؤقت إيقاف، وأداة تحكم للشاشة الرئيسية.
- قوائم تشغيل ومفضلة وسجل استماع محفوظة محليًا عبر Room.
- معادل صوت 10 نطاقات وتأثيرات صوتية خالصة بـ Kotlin (`OtiumAudioProcessor`: Pre-Amp، Bass Boost، Virtualizer، Clarity، Stereo Chorus، Reverb، Crossfeed، وStereo-Linked Peak Limiter) ومحلل طيف (`VisualizerBridge`).
- كلمات أغاني متزامنة من ملفات LRC المجاورة أو من بيانات الملف عند توفرها، مع مسار لجلب الكلمات عبر الشبكة (LRCLIB).
- واجهة تشغيل تعرض غلاف الألبوم والألوان المستخرجة منه.
- نكهتا بناء `github` و`playstore`؛ التحديث داخل التطبيق مفعّل في الأولى ومعطّل في الثانية.

### البنية والبناء

`app/` يحتوي تطبيق أندرويد واختبارات الوحدة. الحد الأدنى هو Android 8.0 ‏(API 26)، ويستخدم البناء JDK 17 وAndroid SDK 35. لبناء نسخة تطوير:

```bash
./gradlew assembleGithubDebug
./gradlew assemblePlaystoreDebug
```

تتطلب كلمات الأغاني عبر الشبكة وتحديثات GitHub اتصالًا بالإنترنت؛ تشغيل الملفات المحلية لا يعتمد عليه. الترخيص: [GPL-3.0](LICENSE).

## English

Otium Audio is a local music player for Android. It is written entirely in Kotlin and Jetpack Compose, using Media3 for playback and background media service, with a pure-Kotlin audio DSP engine.

### Repository contents

- Device-library views for tracks, albums, artists, and folders, with search, sorting, and automatic updates when media files change.
- Background playback with media notification and controls, play queue, playback-speed controls, sleep timer, and a home-screen playback widget.
- Playlists, favorites, and listening history stored locally with Room.
- 10-band equalizer and pure-Kotlin audio effects (`OtiumAudioProcessor`: Pre-Amp, Bass Boost, Virtualizer, Clarity, Stereo Chorus, Reverb, Crossfeed, and Stereo-Linked Peak Limiter) plus a spectrum analyzer (`VisualizerBridge`).
- Synchronized lyrics from adjacent LRC files or embedded metadata when available, plus an online lyrics lookup path (LRCLIB).
- A playback screen using album artwork colors.
- `github` and `playstore` build flavors; in-app updates are enabled for `github` and disabled for `playstore`.

### Layout and build

`app/` contains the Android application and unit tests. The minimum version is Android 8.0 (API 26). The build uses JDK 17 and Android SDK 35.

```bash
./gradlew assembleGithubDebug
./gradlew assemblePlaystoreDebug
```

Online lyrics and GitHub updates require network access; local-file playback does not. License: [GPL-3.0](LICENSE).

---

للتواصل / Contact: [@MA.XRT](https://www.instagram.com/ma.xrt/)
