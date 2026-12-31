## Cat Cursor · BYD Atto 3 Edition v1.0.1 (Android 10 DiLink Fix)

น้องแมวสไตล์ **Soft-Matte Vinyl** วิ่งเล่นและกระโดดเกาะขอบการ์ดบนหน้าจอรถ **BYD Atto 3 (DiLink Android 10)** และมือถือ/แท็บเล็ต Android 8.0+

### สิ่งที่ปรับปรุงใน v1.0.1 (แก้ปัญหาลง APK บนรถ BYD DiLink ไม่ผ่าน)
- ลด `targetSdk` จาก `34` เหลือ `33` และเอา permission/tag เฉพาะ Android 14 (`FOREGROUND_SERVICE_SPECIAL_USE`, `foregroundServiceType="specialUse"`, `<property>`) ออก เพื่อความเข้ากันได้กับ DiLink 3 (Android 10 / `PackageInstaller`)
- ตัด ABI ที่รถไม่ได้ใช้ (`x86` / `x86_64`) เหลือเฉพาะ ARM (`arm64-v8a`, `armeabi-v7a`) พร้อมเปิด `useLegacyPackaging = true` และ R8 shrinking ให้ขนาด `.apk` เล็กลงเกือบครึ่ง ส่งผ่าน Wireless ADB (`atvTools`) / USB ได้เร็วและเสถียรขึ้น
- ลงลายเซ็น v1 + v2 ครบชุดด้วย `community-release.keystore`

### วิธีติดตั้งบนรถ BYD Atto 3
1. **ผ่าน `atvTools` บน iPhone / Android**:
   - เปิด Wireless ADB บนจอรถก่อน (`TestTools` → เปิด Wireless ADB debug)
   - เชื่อมต่อ Wi-Fi / Hotspot เดียวกับรถ **ตรวจสอบให้หัวข้อด้านบนของแอป `atvTools` ขึ้นสถานะเชื่อมต่อแล้ว (ไม่ใช่ `Disconnected`)**
   - กด `Install` เลือกไฟล์ **`CatCursor-Atto3-v1.0.1.apk`** (ถ้ารถเด้งถาม RSA fingerprint ให้กด `Always allow`)
   - *ทริค*: หากกด `Install` แล้วไม่ผ่านโดยไม่บอกสาเหตุ ให้กด **`Send files to Download folder`** แล้วเปิดแท็บ Shell (`>_`) รัน `pm install -r /sdcard/Download/CatCursor-Atto3-v1.0.1.apk` เพื่อดูโค้ดหรือติดตั้งตรง
2. **ผ่านแฟลชไดรฟ์ USB** *(แนะนำถ้ารถยังติดตั้งตรงไม่ได้ / ไม่มีสาย)*:
   - สร้างโฟลเดอร์ชื่อ **`Third Party Apps 66`** (รหัสประเทศไทย `66`) ไว้ที่รากแฟลชไดรฟ์ (FAT32 / exFAT)
   - วางไฟล์ `CatCursor-Atto3-v1.0.1.apk` ลงในโฟลเดอร์นั้นแล้วเสียบพอร์ต USB ข้อมูลของรถ
   - ใส่รหัสผ่าน **`BYD6125F`** แล้วกดติดตั้ง
3. เปิดแอปแล้วกดให้สิทธิ์ **1. แสดงทับแอปอื่น (Overlay)** *(จำเป็น)* และแนะนำเปิด **2. Usage Access** เพื่อให้หลบขอบล่างอัตโนมัติตอนเปิด Maps เต็มจอ และไปที่ตั้งค่า BYD → ปิด **Disable Autostart** สำหรับแอปนี้
