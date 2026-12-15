# Materiale cizmărie (tozma)

Aplicație Android nativă, cu interfață în română, care afișează o listă de furnizori de materiale pentru cizmărie (depozite de piele, tălpi, accesorii pentru încălțăminte), cu adresă, zonă, descriere și link Google Maps pentru fiecare intrare.

Lista nu este inclusă în aplicație: la pornire și la apăsarea butonului „Reîncarcă”, aplicația descarcă fișierul public [`data/warehouses.json`](data/warehouses.json) din ramura `main` a acestui repository și păstrează ultima copie descărcată local, pentru afișare fără conexiune. Astfel, lista se actualizează editând JSON-ul din repository, fără o versiune nouă a aplicației.

Elementele inițiale din `data/warehouses.json` sunt căutări orientative în Google Maps pentru București și zona metropolitană, nu depozite confirmate (`"verified": false`). Confirmă adresa și programul înainte de deplasare.

## Structură

- `android/` — aplicația Android (Kotlin, interfață construită programatic în `MainActivity`); detalii de administrare a listei și de construire în [`android/README.md`](android/README.md)
- `data/warehouses.json` — lista de furnizori, sursa de adevăr pentru intrările afișate (`schema_version` 1)

## Construire

Este necesar JDK 17 și Android SDK Platform 35. Din directorul `android/`:

```bash
./scripts/build-debug.sh
```

APK-ul de debug este generat în `app/build/outputs/apk/debug/app-debug.apk`. Vezi [`android/README.md`](android/README.md) pentru instalarea instrumentelor și a APK-ului pe un dispozitiv.
