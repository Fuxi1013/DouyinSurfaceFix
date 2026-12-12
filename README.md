# DouyinSurfaceFix

涓€涓?LSPosed锛圶posed锛夋ā鍧楋紝鐢ㄤ簬淇**鎶栭煶鐭棰戯紙com.ss.android.ugc.aweme锛夎溅鏈?鎵嬭〃鎻愬彇鐗?*鍦ㄩ儴鍒?Android 11 璁惧涓婄殑涓や釜闂锛?
1. **鎵撳紑涓€鐩磋浆鍦?*锛氬簲鐢ㄧ綉缁滃垵濮嬪寲姝婚攣锛宖eed/璁剧疆璇锋眰姘歌繙鍙戜笉鍑哄幓锛?2. **鍒囧悗鍙板洖鏉ラ粦灞?/ 鏈夊０鏃犵敾闈?*锛氳棰?Surface 琚簲鐢ㄦ彁鍓?`release()`锛屽洖鍒板墠鍙板悗涓嶅啀閲嶅缓銆?
> 浠呴拡瀵规姈闊崇敓鏁堬紙浣滅敤鍩?`com.ss.android.ugc.aweme`锛夛紝涓嶆敼 UI銆佷笉鍘诲箍鍛娿€佷笉涓婁紶浠讳綍鏁版嵁銆?
### 3) 鎶娿€岄潚灏戝勾銆嶆爣绛炬崲鎴愩€屽悓鍩庛€?
杞︽満鐗堢殑椤堕儴鏍囩鏉ヨ嚜 `AwemeSettingsIncSDK.getTabDataList()`锛屾瘡椤规槸
`CarplayTabInfo(tabDef, tabTitle, isDefault)`銆傝鏈嶅姟绔爣璁颁负鏈垚骞寸殑璐﹀彿锛岀涓€椤规槸
`("teen", "闈掑皯骞?)`锛涙垚浜鸿处鍙锋槸 `("nearby", "鍚屽煄")`銆傛爣绛鹃〉鍜?Fragment 閮界敱杩欏悓涓€浠藉垪琛ㄧ敓鎴愩€?
妯″潡 hook 浜?`CarplayTabInfo.getTabDef()` / `getTabTitle()`锛氭妸 `tabDef == "teen"` 鏀瑰啓鎴?`"nearby"`銆佹爣棰樻敼鎴?`"鍚屽煄"`銆傝繖鏍锋爣绛炬爮鍙樻垚 **鍚屽煄 / 鍏虫敞 / 鎺ㄨ崘**锛屽苟涓旂涓€椤电湡鐨勪細鍔犺浇
鍚屽煄 feed锛坒eed type 7锛宔vent `homepage_nearby`锛夛紝涓嶆槸鍙敼涓瓧銆?
### 4) 鍙充晶鎿嶄綔鏍忎笅绉?+ 鎷夊紑闂磋窛

鍙充晶鐐硅禐/璇勮/鏀惰棌/鏇村/澶村儚杩欎竴鍒楋紙`right_menu_ll`锛夊師鏈创鐫€灞忓箷鏈€椤剁锛屾柟褰㈣〃鐩樹笂寰堟尋銆?妯″潡鍦ㄦ瘡娆?`bind` 鍚庡仛涓変欢浜嬶細

- 鏁村垪涓嬬Щ 24px锛屽ご鍍忎笉鍐嶉《鍦ㄦ渶涓婇潰锛?- 姣忎釜鎸夐挳姣斾笂涓€涓啀浣?3px锛屽舰鎴愰棿闅旓紙`avatar_layout` / `digg_layout` /
  `comment_layout` / `collect_layout` / `interactive_layout`锛夛紱
- 搴曢儴鐨勬偓娴煶涔愭寜閽紙`music_cover_container`锛変笅绉诲苟缂╁埌 0.8锛岄伩鍏嶅拰鍙橀珮鐨勬搷浣滄爮閲嶅彔銆?
### 5) 璁剧疆椤靛簳閮ㄧ讲鍚?
鍦ㄨ缃〉锛坄CarplaySettingActivity`锛夋粴鍔ㄥ唴瀹圭殑鏈€鏈熬杩藉姞涓€琛岀伆鑹插皬瀛楋細

> 姝ょ増鏈慨鏀硅€咃細鑺欏腑

瀹炵幇鏂瑰紡锛歨ook 璇?Activity 鐨?`onResume`锛屾壘鍒版渶鍚庝竴椤?`si_car_play_user_protocal` 鐨勭埗甯冨眬锛?鍦ㄥ叾鏈熬 `addView` 涓€涓?TextView锛堝甫 tag 闃查噸澶嶆坊鍔狅級銆?



## 闂涓庝慨澶?
### 1) 涓€鐩磋浆鍦堬紙缃戠粶鍒濆鍖栨閿侊級

鎶栭煶鍚姩鏃朵細璧颁竴鏉″紓姝ュ垵濮嬪寲閾撅細

```
NetInitializer.initTTNetAndCookieManagerAsync()
        鈹斺攢鈹€ initCookieManager()  ->  WebView / CookieManager
                鈹斺攢鈹€ initTTNet()  ->  TTNetInit.setTTNetDepend(...)
```

`NetInitializer.waitingForNetInitialize()` 鏄?`synchronized` 鐨勶紝鍐呴儴 `task.f()` 绛変笂闈㈣繖鏉￠摼鐨?Future銆傞儴鍒嗚澶囦笂 CookieManager/WebView 鍒濆鍖栦細鍗′綇銆丗uture 姘歌繙涓嶅畬鎴愶紝浜庢槸锛?
- 璇ョ嚎绋?*鎸佹湁鐫€ `NetInitializer.class` 绫婚攣**姝荤瓑锛?- 鍏跺畠鎵€鏈夎鑱旂綉鐨勭嚎绋嬪叏閮ㄩ樆濉烇紱
- `TTNetInit.sITTNetDepend` 姘歌繙鏄?null锛岃姹傛姤 `sITTNetDepend is null` / `ERR_TTNET_APP_TIMED_OUT`锛?- UI 涓€鐩磋浆鍦堛€?
妯″潡鍋氫袱浠朵簨锛?
- Hook `TTNetInit.getTTNetDepend()`锛氫负绌烘椂涓诲姩鍙嶅皠璋冪敤 `NetInitializer.initTTNet(context)`锛屽苟锛堝湪闈炰富绾跨▼涓婏級鏈€澶氱瓑寰?6 绉掕瀹冨氨缁紱
- Hook `NetInitializer.waitingForNetInitialize()`锛歍TNet 灏辩华鍚庣洿鎺ヨ烦杩囩瓑寰咃紝**閲婃斁绫婚攣**銆?
### 2) 鍒囧悗鍙伴粦灞?/ 鏈夊０鏃犵敾闈紙Surface 娉勬紡锛?
`CarplaySurfaceView` 鍦?`surfaceDestroyed` 閲屼細璋冪敤涓€涓鏈夐潤鎬佹柟娉?`a(CarplaySurfaceView)`锛?
```java
if (v.a != null) { v.a.release(); v.a = null; }   // a 鏄?Surface 瀛楁
```

浣?`v.a` 鏄?`SurfaceHolder.getSurface()` 杩斿洖鐨?**SurfaceView 鑷繁鐨?Surface**锛屽簲鐢ㄤ晶 `release()` 涔嬪悗妗嗘灦灞傜殑 native handle 琚叧鎺夛紝鍥炲埌鍓嶅彴 SurfaceView 涓嶅啀閲嶅缓锛宍VideoControlViewHolder` 鐨?Surface 瀛楁涓?null锛屾挱鏀惧櫒鍙兘鍑哄０銆佺敾闈㈠叏榛戙€?
妯″潡鍋氫笁浠朵簨锛?
- Hook 涓婇潰閭ｄ釜闈欐€佹柟娉曪細**娓呯┖搴旂敤缂撳瓨瀛楁浣嗚烦杩?`release()`**锛?- Hook `VideoControlViewHolder.doOnReady(...)`锛氭墽琛屽墠鑻?Surface 涓虹┖/鏃犳晥锛屽氨浠庤 ViewHolder 鑷繁鐨?`CarplaySurfaceView` / `KeepSurfaceTextureView` 閲嶆柊鍙栦竴涓湁鏁?Surface 濉洖鍘伙紱
- Hook `onPageResume` / `onFragmentResume` / `surfaceCreated`锛氬欢杩?400ms / 1100ms / 2200ms 閲嶈瘯琛ユ寕 Surface 骞堕噸鏂?dispatch 鎾斁銆?
## 鐗堟湰鍏煎

鎶栭煶鍚勭増鏈殑瀛楁鍚嶆槸娣锋穯鐨勶紙渚嬪 9.9.90 鐨?Surface 瀛楁鍙?`d`锛?.9.1504 鍙?`k`锛夛紝鎵€浠ユā鍧?*鎸夌被鍨嬫煡鎵惧瓧娈?*锛?
| 鐩爣 | 鏌ユ壘鏂瑰紡 |
|---|---|
| Surface | `android.view.Surface` 绫诲瀷鐨勫瓧娈?|
| SurfaceView | `CarplaySurfaceView` 绫诲瀷鐨勫瓧娈?|
| TextureView | `KeepSurfaceTextureView` 绫诲瀷鐨勫瓧娈?|
| doOnReady | 杩斿洖 void銆佸弬鏁颁负 `(boolean, 闈瀊oolean)` 鐨勬柟娉?|
| dispatch | 杩斿洖 void銆佸弬鏁颁负 `(boolean)` 鎴?`(boolean, boolean)` 鐨勬柟娉?|
| 椤堕儴鏍囩 | `CarplayTabInfo.getTabDef()` / `getTabTitle()`锛堟妸 teen 鏄犲皠涓?nearby锛?|

宸插疄娴嬶細鎶栭煶 9.9.90锛坄carplay_xiaoai`锛変笌 9.9.1504锛堝皬澶╂墠鎻愬彇鐗堬級锛屽皬澶╂墠 Z11 / Android 11 / armeabi-v7a锛?16脳468銆?
鏃ュ織 TAG锛歚AwemeFix`锛屾甯稿姞杞戒細鎵撳嵃 `module loaded (v3)`銆?
## 鏋勫缓

闇€瑕侊細

- JDK 17锛堣缃?`JAVA_HOME`锛?- Android SDK锛堣缃?`ANDROID_HOME` 鎴?`ANDROID_SDK_ROOT`锛夛紝鍚?build-tools锛坅apt2 / d8 / zipalign / apksigner锛変笌浠讳竴 platform 鐨?`android.jar`

鍦ㄤ粨搴撴牴鐩綍鎵ц锛?
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
```

浜х墿涓?`DouyinSurfaceFix.apk`锛堜娇鐢ㄨ剼鏈唴鐢熸垚鐨?debug keystore 绛惧悕锛夈€?
涔熷彲浠ョ洿鎺ョ敤 Android Studio 鏂板缓涓€涓?no-activity 宸ョ▼锛屾妸 `src/`銆乣AndroidManifest.xml`銆乣res/`銆乣assets/` 鏀捐繘瀵瑰簲鐩綍鍚庢墦鍖咃紱妯″潡涓嶉渶瑕佷换浣曠晫闈€?
## 瀹夎

```bash
adb install -r DouyinSurfaceFix.apk
# 鍚敤骞跺嬀閫夋姈闊充綔鐢ㄥ煙
adb shell su -c '/data/adb/modules/riru_lsposed/lspd-cli activate com.fuxi.douyinsurfacefix --scope com.ss.android.ugc.aweme --force-stop'
```

娌℃湁 `lspd-cli` 鐨勮瘽锛屽湪 LSPosed 绠＄悊鍣ㄩ噷鍚敤妯″潡銆佸嬀閫夋姈闊炽€佸己鍒跺仠姝㈡姈闊冲悗閲嶅紑鍗冲彲銆?
鍋滅敤锛?
```bash
adb shell su -c '/data/adb/modules/riru_lsposed/lspd-cli disable com.fuxi.douyinsurfacefix'
```

## 璇存槑

- 妯″潡鍙?hook 鎶栭煶杩涚▼鍐呯殑鍑犱釜鏂规硶锛屼笉淇敼 APK銆佷笉鑱旂綉銆佷笉閲囬泦鏁版嵁銆?- 鎶栭煶鐗堟湰鏇存柊鍚庣被鍚?鏂规硶绛惧悕鍙兘鍙樺寲锛屽眾鏃堕渶瑕佹寜涓婇潰鐨勨€滅被鍨嬫煡鎵锯€濇€濊矾閫傞厤銆?- 鏈」鐩粎渚涘涔犱氦娴侊紝璇峰嬁鐢ㄤ簬鍟嗕笟鐢ㄩ€旓紱浣跨敤椋庨櫓鑷礋銆?
## License

MIT
