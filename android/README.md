# Materiale cizmărie (Android)

Aplicație Android nativă, cu interfață în română. La pornire și la apăsarea
butonului „Reîncarcă”, descarcă lista publică
[`data/warehouses.json`](../data/warehouses.json) din ramura `main` a acestui
repository. Ultima copie descărcată este păstrată local pentru afișare fără
conexiune.

## Administrarea listei

Editează `data/warehouses.json` în repository. Păstrează `schema_version` la
`1`, actualizează `updated_at` în format `YYYY-MM-DD` și adaugă obiecte cu:

| Câmp | Înțeles |
| --- | --- |
| `name` | Numele furnizorului |
| `address` | Adresa stradală |
| `area` | Localitatea sau zona |
| `description` | Materialele și detaliile utile |
| `map_url` | Link Google Maps care începe cu `https://` |
| `verified` | `true` numai după verificarea informațiilor |

Elementele inițiale sunt căutări orientative în Google Maps, nu depozite
confirmate. Înlocuiește-le cu informații verificate înainte să le recomanzi
pentru deplasare. Aplicația citește versiunea publicată pe ramura `main`.

## Construire

Este necesar JDK 17. Pentru a instala Gradle 8.9 și Android SDK Platform 35 în
locații din directorul personal (în afara repository-ului), inspectează și
rulează `scripts/setup-android-tools.sh`. Scriptul cere confirmarea licențelor
Android. Nu îl executa dacă nu dorești aceste instalări.

Din directorul `android/`:

```bash
./scripts/build-debug.sh
```

APK-ul de debug este generat în `app/build/outputs/apk/debug/app-debug.apk`.
Pentru instalare pe un dispozitiv conectat cu ADB, după construirea SDK-ului:

```bash
"$ANDROID_SDK_ROOT/platform-tools/adb" install -r app/build/outputs/apk/debug/app-debug.apk
```

Proiectul nu are încă teste automate.
