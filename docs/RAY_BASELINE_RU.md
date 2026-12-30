# Ray Car Player / Ray Car OS — итоговый отчёт

## 1. Цель

Превратить старую автомобильную магнитолу K2001 (Allwinner T3, Android 4.4.2, 770 МиБ RAM, 800×480) в быструю, чистую и современную мультимедиа-систему в стиле **Ford Focus II (2008, рестайлинг)**, сохранив все штатные функции (звонки, камера, кнопки руля, радио, штатный звук).

## 2. Текущий статус (достигнуто)

| Этап | Статус |
|---|---|
| Диагностика 1.0 / 2.0 / 3.0 | Выполнено (`diagnostics/`) |
| Беспроводной root ADB (`SERIAL`) | Выполнено (`uid=0(root)`) |
| Бэкап на флешку (`/mnt/udisk/backup/`) | Выполнено (`update.zip`, 8 дублей APK, 5 системных BT/NWD APK, `TXZ`, `EasyConn`) |
| Оптимизация RAM (отключены 20 пакетов + удалены `TXZ`/`EasyConn`) | Выполнено — **свободно ~512 МБ из 770 МБ (~66.5%)**, ZRAM = `0 КБ` |
| Очистка `/cache/update.zip` | Выполнено (`541.6 МБ → 0.9 МБ`) |
| Полный дамп системных APK (13 файлов + `settings-mcu-dump.txt`) | Выполнено (`diagnostics/apks/`) |
| Отключены штатные оверлеи `com.nwd.volumeview` и `com.nwd.android.phone/.FloatBar` | Выполнено (обратимо через `pm enable`) |
| **Ray Car OS 5.0** (`player/out/RayPlayer.apk`) | **Собран, установлен и проверен (`44 КБ APK`, `5.6 МБ PSS`)** |

## 3. Прорыв по памяти и производительности

| Показатель | До (v3 «Покой») | После оптимизации | Изменение |
|---|---:|---:|---:|
| `MemFree` | 50.1 МБ | **314.0 МБ** | **×6.3** |
| `MemFree + Cached` | 171.2 МБ | **512.4 МБ** | **+341.2 МБ (~3×)** |
| `ZRAM / Swap` занято | 31.8 МБ | **0.0 МБ** | **−100%** |
| Потоки в системе (`threads`) | 1340 | **858** | **−36%** |
| `/cache` занято | 541.6 МБ | **0.9 МБ** | **−540.7 МБ** |
| Память нашего плеера (`app.ray.player`) | 33.5 МБ (с иконками) | **5.6 МБ PSS** | **в 6× легче** |

## 4. Вскрытые реальные протоколы K2001

### Bluetooth и звонки (`com.bt.bc03.BTService`)
- `com.goodocom.gocsdk.service.GocsdkService` на этой прошивке не используется (`Connection refused`).
- Настоящий BT-сервис: **`com.bt.bc03.BTService`** (`com.bt.BTFeature` AIDL):
  - `playControl(int)` (`tx=23`): `0=PLAY`, `1=PAUSE`, `2=NEXT`, `3=PREVIOUS`
  - `isBTMusicPlaying()` (`tx=24`), `isConnectA2DP()` (`tx=36`), `isConnectAVRCP()` (`tx=37`)
  - `answerCall()` (`tx=14`), `cancelCall()` (`tx=15`)
  - `setBtMusicMute()` (`tx=39`), `setMute()` (`tx=58`), `queryA2dpId3Info()` (`tx=60`)
- Реальные события: `com.bt.ACTION_AVRCP_MUSIC_ID3` (`extra_avrcp_id3_title`, `extra_avrcp_id3_artist`), `ACTION_BT_MUSIC_PLAY/PAUSE`, `ACTION_A2DP_ESTABLISHED/RELEASE`, `ACTION_AVRCP_RELEASE`, `ACTION_BT_HFP_ESTABLISHED/RELEASE`, `ACTION_BT_INCOMING_*`.

### MCU / UART (`com.nwd.kernel.service.KernelService`, `IKernelFeature`)
- Формат кадра: `[0xF0, len, type, dataType, d0, d1, ..., checksum]`, где `checksum = sum(bytes[1..len-2]) & 0xFF`.
- **10-полосный аппаратный DSP (`0..6`, центр `3`)**:
  - `F0 05 0D 04 00 <0x0B..0x14> <val> <sum>` (`32 Гц .. 16 кГц`).
- **Прямая системная громкость (`0..40`)**:
  - `F0 05 0D 01 00 0E <vol> <sum>` (без серии бипов).
- **Шаговая громкость**:
  - `VOL_UP`: `F0 05 01 01 00 00 0E 15` (`K:14` / `OS:2`)
  - `VOL_DOWN`: `F0 05 01 01 00 00 0F 16` (`K:15` / `OS:3`)
- **Переключение источника на BT-музыку**:
  - `com.nwd.action.ACTION_REQUEST_CHANGE_SOURCE`, `extra_source_id = (byte) -125` (`0x83`, `Appid=15`).
- **События состояния**:
  - `com.nwd.ACTION_MUTE_STATE_CHANGE` (`extra_mute_state`)
  - `com.nwd.ACTION_OS_WAKE_UP`
  - `com.nwd.action.ACTION_KEY_VALUE` (`byte extra_key_value`)
  - `com.nwd.action.ACTION_OS_KEY_VALUE`

### Кнопки руля (`McuKeyValue` + CAN)
- Полная таблица кодов из `KernelService.apk`: `2=MUTE`, `4=RADIO`, `5=NEXT`, `6=PREVIOUS`, `7=PLAY`, `11=NAVI`, `13=LOUD`, `14=VOL_UP`, `15=VOL_DOWN`, `21=ACCEPT_CALL`, `22=CANCEL_CALL`, `23=MODE`, `30=EQ`, `31=STOP`, `99=BT_MUSIC`.
- В `settings.db` сейчас: `factory_can_number = 0`, `factory_steerwheel_type = 0`, `mcu_steering_wheel_state = 8192`.
- В `CanAllInOne.apk` обнаружены **4 полных CAN-драйвера Ford** (`hiworld`, `raise`, `simple`, `xinbas`) с `ICommonParams$swcKeyAction`.

## 5. Архитектура Ray Car OS 5.0 (`player/`)

- `MainActivity.java` — минималистичный 800×480 интерфейс:
  - левая панель (`78 dp`): часы, одна кнопка **`МЕНЮ`** (выдвижная шторка), высокая сенсорная шкала громкости **`0..40`**, **`MUTE`**;
  - 5 разделов: **Музыка · Приложения · Эквалайзер (10-полосный аппаратный DSP) · Руль · Настройки** (с выбором темы и кнопкой «Обычный лаунчер»);
  - 4 темы: **`Focus Red` (`#FF1E27`)**, **`Unit Blue`**, **`Ice OEM`**, **`Spotify`**.
- `GocBridge.java` — прямой `BTFeature` AIDL + `com.bt.ACTION_*` + фоновый опрос статуса подключения.
- `KernelBridge.java` — прямой `IKernelFeature` UART (10-полосный DSP, прямая громкость, `SourceId=-125`).
- `SwcBridge.java` — перехват и переназначение кнопок руля с человеческими именами.
- `RayCoreService.java` — фоновый сервис для глобальной работы руля, звонков и `ACTION_OS_WAKE_UP`.
- `ArtView.java`, `IconButton.java`, `EqSlider.java`, `VolumeBar.java`, `CallButton.java`, `Theme.java` — лёгкие `Canvas`-компоненты без внешних библиотек.

## 6. Подготовленные скрипты (`scripts/`)

- `optimize-headunit.sh` / `restore-headunit.sh` — обратимое отключение/восстановление 20 пакетов.
- `pull-bt-apks.sh` / `pull-car-settings.sh` — read-only выгрузка системных APK и `settings-mcu-dump.txt`.
- `live-monitor.py` — живой монитор `logcat` + UART-кадров с опциональной отправкой на сервер (`RAY_LOG_URL`).
- `backup-duplicates.sh` — скрипт бэкапа дубликатов.

## 7. Что осталось довести при следующем выходе в машину

1. **Проверить штатное обучение руля** (и при наличии CAN-адаптера Focus II выбрать профиль `hiworld`/`raise`/`simple`/`xinbas`).
2. **Проверить 10-полосный DSP на слух** и переключение **Радио → Ray Car OS** (`SourceId = -125`).
3. **Учесть `ClearAllTask`** (`com.nwd.android.onekeyclear`) при выключении зажигания — добавить `app.ray.player` в исключения или сделать его главным лаунчером (`HOME`).
4. **По желанию:** нативный экран FM-радио поверх `com.nwd.radio.service` и опциональная подгрузка обложек по Wi-Fi.
