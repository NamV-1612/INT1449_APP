# Sổ Tay Kiến Thức Audio & Tab 2 — Nam (TV2 · Bản Hoàn Thiện)

Tài liệu này tổng hợp **toàn bộ kiến thức phía sau phần code của Nam** (`audio/`, `ui/eq/`, `ui/soundtest/`, `AndroidManifest.xml`) bằng ngôn ngữ đời thường để bạn **đọc hiểu 100%**, tự kiểm thử trên máy thật và trả lời tự tin 30 giây khi bảo vệ đồ án.

---

## 1. Bức tranh toàn cảnh: `audioSessionId` & Pipeline Thống nhất

Mỗi luồng âm thanh phát ra trong Android đều được cấp một **"mã vé" (`audioSessionId`)**:

1. **Nhạc phát ngay trong app SOUNDIFF (`MediaPlayer` WAV mẫu & `LocalPcmPlayer` PCM cho nhạc chọn từ máy):**
   - **Nhạc mẫu có sẵn (`res/raw/`):** 6 file `.wav` (`sample_demo_beat.wav`, `sample_step1_bass.wav`..`sample_step5_vshape.wav`) phát qua `MediaPlayer`, đi qua đường **Software Mixer (`MixerThread`)**.
   - **Nhạc import từ máy (`playUri` — MP3/M4A/FLAC/OGG):** Được **`LocalPcmPlayer`** giải mã bằng `MediaExtractor` + `MediaCodec` ra **PCM thuần (`AudioTrack` `MODE_STREAM`)** để đi qua `MixerThread` giống hệt file WAV, thay vì đi vào đường nén *Compressed Audio Offload* của phần cứng (tránh lỗi bị max volume trên ROM MIUI/HyperOS khi gắn `DynamicsProcessing`).
   - App gắn `DspSessionEffects` + `Visualizer` vào đúng `audioSessionId` của phiên đang phát.

2. **Chế độ "Ứng dụng ngoài" (`EqForegroundService` luôn sống + `Session 0` + `AudioPlaybackCallback` + `OPEN_AUDIO_EFFECT_CONTROL_SESSION`):**
   - **`EqForegroundService` luôn chạy suốt khi công tắc EQ bật (`eqEnabled == true`)** — không còn tắt/bật lại mỗi khi bấm Play/Pause nhạc mẫu, loại bỏ hoàn toàn race-condition `onDestroy()` hủy nhầm bộ EQ của `MediaPlayer`.
   - Khi nhạc nội bộ đang dừng, DSP tự bám **Session 0** (toàn hệ thống) với `priority = 1000`, đồng thời bắt `OPEN_AUDIO_EFFECT_CONTROL_SESSION` (`ContextCompat.RECEIVER_EXPORTED`) để bám vào session riêng của Spotify/SoundCloud/Zing MP3, và đăng ký **`AudioManager.AudioPlaybackCallback`** (API 26+) để chủ động phát hiện khi có nguồn `USAGE_MEDIA` ngoài bắt đầu phát (kể cả mở sẵn trước SOUNDIFF).
   - *Khóa phím âm lượng:* Cả `MainActivity` và `SoundTestActivity` đều gắn `volumeControlStream = AudioManager.STREAM_MUSIC` ngay trong `onCreate()` để nút cứng luôn điều chỉnh kênh Media thay vì kênh Chuông.

---

## 2. Giải thích chi tiết từng file Nam phụ trách

### A. [DspSessionEffects.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/audio/DspSessionEffects.kt) — Bộ xử lý DSP cốt lõi (API 28+ & API 26–27)
- **Tách dùng chung:** Đóng gói toàn bộ bộ xử lý hiệu ứng vào 1 class độc lập để dùng chung cho cả `AudioEngine` (Tab 2) và `SoundTestAudioPlayer` (Đo gu A/B).
- **Android 9+ (API 28+) dùng `DynamicsProcessing`:**
  - Dùng biến thể `VARIANT_FAVOR_FREQUENCY_RESOLUTION`, **5 dải Post-EQ** với các mốc cắt `DP_CUTOFFS_HZ = [120, 460, 1800, 7100, 20000] Hz` (ứng với 5 mốc tâm giao diện `60 / 230 / 910 / 3.6k / 14k Hz`).
  - Tầng **`Limiter`** ở cuối chuỗi đã tinh chỉnh dịu hơn (`attack = 2.0ms`, `release = 80.0ms`, `ratio = 4.0:1`, `threshold = -0.5f`, `postGain = 0.0f`) giúp giữ nguyên độ nảy của EQ khi kéo dB mà vẫn chống vỡ tiếng (clipping).
  - **`computeInputGainDb()`:**
    - `CUSTOM`, `STREET`, `FPS`: giữ **`0.0 dB`** trung tính (đã bỏ Auto Makeup Gain cộng `+2.5..+8.0 dB` ảo để tránh làm âm lượng tăng đột ngột khi vặn nhỏ volume và tránh ép tín hiệu đập trần Limiter).
    - `NIGHT` (Ban đêm): hạ cố định **`-4.0 dB`** để âm dịu, dễ ngủ.
- **Android 8 (API 26–27) hoặc máy chặn `DynamicsProcessing`:** Tự động fallback sang `Equalizer` (`1 dB = 100 mB`, nội suy logarit theo `ln(freqHz)` tại `interpolate5BandDb`, kẹp theo `bandLevelRange`).
- **Tăng âm trầm & Không gian:** Gắn thêm `BassBoost` & `Virtualizer` (`0..100%` ánh xạ `0..1000` strength).

### B. [LocalPcmPlayer.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/audio/LocalPcmPlayer.kt) — Giải mã PCM thuần cho nhạc máy
- Đọc URI bằng `MediaExtractor`, giải mã âm thanh nén (MP3, M4A/AAC, FLAC, OGG) qua `MediaCodec` thành luồng PCM và phát ra `AudioTrack` (`AudioTrack.MODE_STREAM`).
- Tự lắng nghe `MediaCodec.INFO_OUTPUT_FORMAT_CHANGED` để khởi tạo `AudioTrack` đúng chuẩn `sampleRate`, `channelCount`, `pcmEncoding`, thông báo `audioSessionId` ra `AudioEngine` gắn DSP xong trước khi `track.play()`.
- Hỗ trợ pause/resume, kéo tua `seekTo()`, đếm `currentPositionMs()`, tự lặp lại khi hết bài (`BUFFER_FLAG_END_OF_STREAM`), và fallback sạch về `MediaPlayer` nếu gặp file lạ.

### C. [AudioEngine.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/audio/AudioEngine.kt)
- **Mẫu Singleton (`getInstance(context)` + `applicationContext`):** Cả app chỉ có 1 trình phát, chuyển tab hay đổi ngôn ngữ không làm đứt nhạc.
- **Quản lý 2 nguồn nội bộ + nguồn ngoài mạch lạc:** Dùng `internalPlayingSessionId` và `externalSessionId` tách biệt. Khi nhạc nội bộ phát → gắn DSP lên `internalPlayingSessionId`; khi Pause → nhả về `externalSessionId` (nếu có) hoặc **Session 0** trên `EqForegroundService` đang chạy sẵn (`onForegroundServiceStarted()`, `onForegroundServiceStopped()`, `onExternalPlaybackActivityDetected()`).
- **Quyền `RECORD_AUDIO` cho `Visualizer`:** Bọc trong `attachVisualizerSafely()` với `try/catch`; từ chối quyền Micro thì EQ và nhạc vẫn chạy bình thường.
- **Chống ồn rút tai nghe (`ACTION_AUDIO_BECOMING_NOISY`):** Rút giắc/ngắt Bluetooth sẽ gọi `pauseInternalPlayback()` ngay và cập nhật `speakerWarning` trong `EqStateHolder`.
- **`setAbTestBypass(true/false)`:** Tạm tắt DSP Session 0 khi mở Đo gu A/B để tránh chồng EQ 2 lần.

### D. [EqForegroundService.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/audio/EqForegroundService.kt), [notification_context_bar.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/res/layout/notification_context_bar.xml) & [AndroidManifest.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/AndroidManifest.xml)
- Khai báo `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` (`android:foregroundServiceType="mediaPlayback"`) và `POST_NOTIFICATIONS`.
- Đăng ký `AudioManager.AudioPlaybackCallback` + `OPEN_AUDIO_EFFECT_CONTROL_SESSION` + quan sát `EqStateHolder.state` real-time.
- **Thanh thông báo chỉnh nhanh 4 môi trường:** Dùng `RemoteViews` + `NotificationCompat.DecoratedCustomViewStyle()` + 4 `PendingIntent.getService` (`ACTION_SET_CONTEXT`: *Tùy chỉnh / Ban đêm / Ngoài phố / FPS*) và nút `Tắt EQ` (`ACTION_STOP`) đồng bộ 2 chiều với `HeadphoneRepository` và `EqStateHolder`.

### E. [ContextProfileResolver.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/audio/ContextProfileResolver.kt) & [EqStateHolder.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/audio/EqStateHolder.kt)
- **Tách rạch ròi `Tùy chỉnh` với 3 Profile tự động:** `CUSTOM` lấy `proOffsets` chỉnh tay; `NIGHT / STREET / FPS` giải mã đường cong riêng của từng tai nghe mà không làm mất cấu hình `CUSTOM`.
- **Đồng bộ 2 chiều Cơ bản (3 dải) ↔ Nâng cao (5 dải):** `withBasicBand()` và `withProBand()` cập nhật đối xứng `proOffsets` và `basicOffsets`.

### F. [EqCurveView.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/eq/EqCurveView.kt), [VerticalFaderSeekBar.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/eq/VerticalFaderSeekBar.kt) & [EqFragment.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/eq/EqFragment.kt)
- **`EqCurveView`:** Vẽ lưới `-12..+12 dB`, đường `0 dB` nét đứt, đường cong Cubic Bezier mượt + hiệu ứng morph `200ms` khi đổi trạng thái/preset.
- **`VerticalFaderSeekBar`:** Tự vẽ rãnh dọc và bắt tọa độ `Y` trực tiếp `1:1`.
- **Tab 2 UI (`fragment_eq.xml` & `EqFragment`):** Cân chiều cao khung Cơ bản (`272dp`) tương đồng Nâng cao, pill `Cơ bản | Nâng cao` gọn `28dp`, và làm mờ blur toàn bộ `tab2_eq_body` (`RenderEffect` `16f` API 31+) khi đang bật Profile môi trường tự động.

### G. Đo gu A/B 10 bước — [SoundTestActivity.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/soundtest/SoundTestActivity.kt), [SoundTestAudioPlayer.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/soundtest/SoundTestAudioPlayer.kt) & [SoundTestCalculator.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/soundtest/SoundTestCalculator.kt)
- **10 bước phổ rộng (`-12..+12 dB`):** `60Hz Sub-Bass` → `Tilt`. Chạy `volumeControlStream = AudioManager.STREAM_MUSIC` + `SoundTestAudioPlayer` độc lập, áp dụng xong ghi đè sạch kết quả vào `EqStateHolder`.

---

## 3. Checklist tự kiểm thử nhanh phần Audio & Tab 2

1. **Nhạc mẫu vs Nhạc import từ máy (Volume & EQ):** Phát `sample_demo_beat`, giảm/tắt nút âm lượng cứng kiểm tra giảm tuyến tính; sau đó mở Player Drawer → **Chọn file nhạc MP3/WAV từ máy** (`LocalPcmPlayer`) → kiểm tra volume không bị nổ max, tua bài mượt và kéo 5 cần EQ thấy đổi chất âm rõ rệt.
2. **Thông báo 4 môi trường:** Kéo thanh thông báo của máy xuống → bấm **Ban đêm / Ngoài phố / FPS / Tùy chỉnh** → kiểm tra Tab 1 & Tab 2 đổi theo tức thì; bấm **Tắt EQ** trên thông báo → công tắc EQ trong app tắt đồng bộ.
3. **2 chế độ Cơ bản / Nâng cao & Blur Profile:** Kéo cần ở Tab 2 xem đồ thị `EqCurveView` uốn mượt; bật `Ban đêm` xem vùng EQ mờ blur và banner bấm quay lại `Tùy chỉnh`.
4. **Đo gu A/B 10 bước & App ngoài:** Hoàn tất 10 bước A/B kiểm tra đường cong Tab 2 cập nhật chuẩn; dừng nhạc mẫu mở Spotify/YouTube kiểm tra `EqForegroundService` (`Session 0` + `AudioPlaybackCallback`).

---

## 4. Gợi ý trả lời 30 giây khi giảng viên hỏi bảo vệ

- **"Tại sao nhạc MP3 chọn từ máy ban đầu hay bị max volume còn nhạc WAV mẫu thì không, và em đã xử lý ra sao?"**
  → *"Dạ vì file WAV đi qua `MixerThread` của Android nên nút volume và `DynamicsProcessing` hoạt động chuẩn, còn file MP3 nén dài đi qua đường phần cứng Compressed Audio Offload dễ bị HAL khóa gain max lúc gắn DSP. Em đã viết `LocalPcmPlayer` dùng `MediaExtractor` + `MediaCodec` + `AudioTrack` giải mã MP3/M4A ra PCM thuần ngay trong app, kèm gắn `volumeControlStream = STREAM_MUSIC` và bỏ auto-boost `+8 dB` để volume và EQ đều chuẩn."*
- **"App chỉnh EQ cho ứng dụng ngoài và đổi nhanh trên thanh thông báo như thế nào?"**
  → *"Em giữ `EqForegroundService` (`mediaPlayback`) chạy liên tục khi EQ bật: gắn `Session 0`, bắt `OPEN_AUDIO_EFFECT_CONTROL_SESSION`, và dùng `AudioPlaybackCallback` tự nhận diện nguồn `USAGE_MEDIA` mới; đồng thời dùng `RemoteViews` + `PendingIntent.getService` đặt 4 nút môi trường ngay trên Notification để đổi EQ không cần mở app."*
- **"Tại sao chọn `DynamicsProcessing` + `Limiter` và tránh xung đột khi Đo gu A/B?"**
  → *"Android 9+ dùng `DynamicsProcessing` chuẩn tần số cắt 5 dải và `Limiter -0.5 dB (ratio 4:1)` chống rè mà không làm dẹt tiếng (API 26–27 fallback `Equalizer` logarit). Lúc vào `SoundTestActivity` thì bật `setAbTestBypass(true)` tắt Session 0 để `SoundTestAudioPlayer` phát độc lập không bị EQ chồng kép."*
