# Application (Android app store ส่วนตัว)

แอปสโตร์ที่ดึงรายการแอปจาก **Google Sheet** แล้วไปหา APK ล่าสุดจาก **GitHub Releases** ของแต่ละแอป
ติดตั้งผ่าน PackageInstaller (ระบบ Android จะขึ้นหน้ายืนยันเสมอ) และอัปเดตตัวสโตร์เองได้

> โปรเจกต์นี้ผมยังไม่ได้ build จริงในที่ที่เขียน (ไม่มี Android SDK) รอบแรกที่รัน GitHub Actions
> ถ้าขึ้น error ให้ก๊อปบรรทัดที่เป็นสีแดงมาให้ผม แก้ได้ทันที

## ถ้าใช้ Android CI ของคุณเอง (ไม่ใช่ release.yml ตัวนี้)

- ต้องใช้ **JDK 17** (`java-version: '17'`) เพราะ Android Gradle Plugin 8.5 ไม่รองรับ JDK 11
- ต้องมีไฟล์ `gradlew` + โฟลเดอร์ `gradle/wrapper` ใน repo (ในแพ็กเกจนี้มีให้แล้ว อย่าลืมอัปโหลดขึ้นไปด้วย)
- ใช้คำสั่ง `./gradlew assembleRelease` ได้เลย ถ้ายังไม่ตั้ง keystore จะเซ็นด้วย debug key (ใช้ทดสอบได้ แต่อัปเดตทับกันไม่ได้)

## ถ้า Actions ไม่รันเลย / ไม่มีไฟล์ให้โหลด

1. ไฟล์ workflow ต้องอยู่ที่ `.github/workflows/release.yml` **ที่รากของ repo** (ไม่ใช่ในโฟลเดอร์ย่อยที่เกิดจากการแตก zip)
2. โฟลเดอร์ `.github` เป็นโฟลเดอร์ซ่อน การลากวางหลายไฟล์ขึ้นเว็บ GitHub มักข้ามมันไป
   วิธีชัวร์: ในหน้า repo กด Add file → Create new file → พิมพ์ชื่อ `.github/workflows/release.yml` แล้ววางเนื้อหาจากไฟล์
3. แท็บ Actions ต้องเปิดอยู่ (Settings → Actions → General → Allow all actions)
4. หลัง push เข้า main จะ build ให้เอง หรือกด Actions → Build APK → **Run workflow** ก็ได้
5. ไฟล์ APK อยู่ที่ Actions → กดเข้า run ล่าสุด → ส่วน **Artifacts** ด้านล่างสุด (ชื่อ Application-apk)
6. ถ้าใช้ "Android CI" ตัวสำเร็จรูปของ GitHub มันแค่ build เฉย ๆ ไม่อัปโหลดไฟล์ให้ ต้องใช้ workflow ตัวนี้แทน

> ลิงก์ชีตของคุณถูกใส่เป็นค่าเริ่มต้นใน `app/build.gradle.kts` แล้ว (ใช้ `output=csv` ไม่ใช่ `ods`)
> ชีตที่ Publish to web แล้ว ใครมีลิงก์ก็เปิดอ่านได้ อย่าใส่ข้อมูลลับในชีต

## 1) สร้าง repo และอัปโหลดโปรเจกต์

1. สร้าง repo บน GitHub ชื่อเช่น `application-store` ตั้งเป็น **Public**
2. อัปโหลดไฟล์ทั้งหมดในโฟลเดอร์นี้ขึ้นไป (รวมโฟลเดอร์ `.github`)
3. (ถ้าอยากเปลี่ยนชื่อแพ็กเกจ) แก้ `applicationId` ใน `app/build.gradle.kts` **ก่อนปล่อยเวอร์ชันแรก**
   ห้ามเปลี่ยนทีหลัง ไม่งั้นมือถือจะมองเป็นคนละแอปและอัปเดตทับไม่ได้

## 2) สร้าง keystore (ทำครั้งเดียว แล้วเก็บไว้ให้ดี)

บนคอมพิวเตอร์ที่มี Java:

```bash
keytool -genkeypair -v -keystore release.jks -alias store \
  -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 release.jks      # Mac: base64 -i release.jks
```

ไปที่ repo → Settings → Secrets and variables → Actions → **Secrets** แล้วเพิ่ม 4 ค่า

| ชื่อ | ค่า |
|---|---|
| `KEYSTORE_BASE64` | ข้อความยาว ๆ ที่ได้จากคำสั่ง base64 |
| `KEYSTORE_PASSWORD` | รหัสผ่าน keystore |
| `KEY_ALIAS` | `store` (หรือชื่อที่ตั้ง) |
| `KEY_PASSWORD` | รหัสผ่านของ key |

**สำรองไฟล์ `release.jks` และรหัสผ่านไว้อย่างน้อย 2 ที่** ถ้าหายจะอัปเดตแอปเดิมทับไม่ได้อีก

## 3) ทำ Google Sheet รายการแอป

1. สร้างชีตใหม่ ใส่หัวคอลัมน์แถวแรกตามไฟล์ `catalog-template.csv`

| คอลัมน์ | ความหมาย |
|---|---|
| `name` | ชื่อที่แสดง |
| `package` | **ต้องตรงกับ applicationId ของ APK จริง** (ใช้เช็กว่าติดตั้งแล้วหรือยัง) |
| `repo` | `ชื่อบัญชี/ชื่อrepo` ของแอปนั้นบน GitHub (ต้อง Public และมี Release ที่แนบไฟล์ .apk) |
| `category` | หมวดหมู่ (ตั้งชื่อใหม่ได้เลย หน้า Categories จะขึ้นเอง) |
| `description` | คำอธิบายสั้น ๆ |
| `icon_url` | (ไม่บังคับ) ลิงก์รูปไอคอน .png ถ้าว่างจะใช้ตัวอักษรแรก |
| `screenshots` | (ไม่บังคับ) รูปตัวอย่างหน้าจอ หลายรูปคั่นด้วย `|` หรือเว้นวรรค | ลิงก์รูปตรง ๆ เช่น `raw.githubusercontent.com/...` หรือลิงก์แชร์ Google Drive (แอปแปลงให้เอง) |
| `apk_url`, `version` | (ไม่บังคับ) ใช้เมื่อไฟล์ไม่ได้อยู่บน GitHub: ใส่ลิงก์ตรงและเลขเวอร์ชันเอง |

2. ใส่แถวของตัวสโตร์เองด้วย (package = applicationId ของสโตร์) จะได้อัปเดตตัวเองจากในแอปได้
3. ชีต → File → Share → **Publish to web** → เลือกชีต + รูปแบบ **CSV** → Publish → ก๊อปลิงก์
4. ลิงก์นี้ใส่ได้ 2 ที่ (เลือกที่เดียวพอ)
   - ใน repo → Settings → Secrets and variables → Actions → **Variables** → `CATALOG_URL` (ฝังตอน build)
   - หรือใส่ในแอปที่หน้า Settings → Catalog (ไม่ต้อง build ใหม่)

## 4) ปล่อยเวอร์ชัน

```bash
git tag v1.0.0
git push --tags
```

GitHub Actions จะ build, เซ็นด้วย keystore, แล้วสร้าง Release พร้อมไฟล์ `Application.apk`
ครั้งต่อไปแค่เพิ่มเลขเวอร์ชัน (`v1.0.1`, `v1.1.0` ...) ระบบตั้ง `versionCode` ให้เองจากเลขรอบที่รัน

## 5) ติดตั้งบนมือถือ

1. โหลด `Application.apk` จากหน้า Release ลงมือถือ แล้วเปิด (ครั้งแรกต้องอนุญาต "ติดตั้งแอปที่ไม่รู้จัก")
2. เปิดแอป → Settings → ใส่ลิงก์ชีต (ถ้ายังไม่ได้ฝังตอน build) → Save & refresh
3. กลับหน้า Home จะเห็นรายการแอปจากชีต กด Install ได้เลย

## วิธีเพิ่มแอป / ออกอัปเดต (ไม่ต้องแก้โค้ด)

- **เพิ่มแอปใหม่:** เพิ่มหนึ่งแถวในชีต
- **ออกเวอร์ชันใหม่ของแอปนั้น:** สร้าง Release ใหม่ใน repo ของแอปนั้น แนบไฟล์ .apk
  แอปสโตร์เช็กเองเมื่อเปิดแอป (ห่างจากครั้งก่อนเกิน 30 นาที) หรือกดปุ่มรีเฟรช

## ข้อควรรู้

- ติดตั้งทับ/อัปเดตได้โดยข้อมูลไม่หาย ถ้า **applicationId เดิม + keystore เดิม + versionCode สูงขึ้น**
- ถ้าขึ้น "ลายเซ็นไม่ตรง" แปลว่า APK ใหม่เซ็นด้วยคนละ keystore กับที่ติดตั้งอยู่
- GitHub API ไม่ล็อกอินเรียกได้ราว 60 ครั้ง/ชั่วโมง/IP (1 ครั้งต่อแอปต่อการรีเฟรช) แอปแคชผลไว้ให้
- ถ้า GitHub ส่งค่า SHA-256 ของไฟล์มาด้วย แอปจะตรวจก่อนติดตั้ง
- Huawei บางรุ่นมีตัวตรวจความปลอดภัยของระบบเด้งขึ้นตอนติดตั้ง แอปควบคุมไม่ได้
- HarmonyOS NEXT (รุ่นใหม่ที่ไม่ใช่ Android) ติดตั้ง APK ไม่ได้
- อย่าแจก APK ของแอปคนอื่นที่คุณไม่มีสิทธิ์เผยแพร่ ใส่เฉพาะแอปของคุณหรือแอปที่เจ้าของแจก APK เอง

- ช่อง `repo` ใส่ได้ทั้ง `ชื่อบัญชี/ชื่อrepo` หรือลิงก์เต็ม รวมถึงที่ลงท้าย `.git` (แอปตัดให้เอง)
- ถ้าข้อมูลเวอร์ชัน/ขนาดขึ้นเป็น `—` เปิดหน้ารายละเอียดของแอปนั้นจะมีข้อความสีแดงบอกสาเหตุ

- ไอคอนของแอปอยู่ที่ `app/src/main/res/drawable-nodpi/ic_launcher_foreground.png` (พื้นหลังสี `ic_launcher_background` ใน `res/values/colors.xml`) และไฟล์ `icon.png` ที่รากของ repo ใช้เป็น `icon_url` ของแถวตัวสโตร์ในชีตได้ เช่น `https://raw.githubusercontent.com/ชื่อบัญชี/ชื่อrepo/main/icon.png`
