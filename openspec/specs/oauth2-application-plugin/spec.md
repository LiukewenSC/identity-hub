# oauth2-application-plugin Specification

## Purpose

瀹氫箟 OAuth2 搴旂敤浣滀负鐙珛搴旂敤鎻掍欢鏃剁殑鎺堟潈鐮佸洖璺炽€乼oken 浜ゆ崲銆乽serinfo 涓庡吋瀹圭鐐硅涓猴紝浣跨幇鏈夐潤鎬?SP 闂幆鍦ㄦ娊绂诲悗淇濇寔涓嶅彉銆?

## Requirements

### Requirement: OAuth2 搴旂敤蹇呴』閫氳繃鎺堟潈鐮佸洖璺?
绯荤粺 SHALL 璁?OAuth2 搴旂敤閫氳繃閫氱敤鎺堟潈鍏ュ彛鍙戣捣鎺堟潈锛屽苟鍦ㄧ櫥褰曞畬鎴愬悗鐢熸垚鎼哄甫涓€娆℃€ф巿鏉冪爜涓?`state` 鐨?GET 鍥炶烦銆傛巿鏉冨叆鍙?MUST 鏍￠獙 `response_type=code`銆乣client_id` 涓庡凡鐧昏鐨勫洖璋冨湴鍧€锛涘凡鏈夋湁鏁堢櫥褰曚細璇濇椂 MUST 鐩存帴瀹屾垚鍥炶烦锛屼笉瑕佹眰鐢ㄦ埛閲嶆柊璁よ瘉銆?
#### Scenario: 鏈櫥褰曠敤鎴峰彂璧?OAuth2 鎺堟潈

- **WHEN** 鏈櫥褰曠敤鎴疯闂?OAuth2 搴旂敤鐨勬巿鏉冨叆鍙ｅ苟鎼哄甫鏈夋晥鍙傛暟
- **THEN** 绯荤粺 MUST 鍒涘缓鐧诲綍鎬佸苟鎶婃祻瑙堝櫒閫佸埌鐧诲綍椤?- **AND** 鐧诲綍瀹屾垚鍚?MUST 浠?GET 鏂瑰紡鍥炲埌鐧昏鐨勫洖璋冨湴鍧€骞舵惡甯︽巿鏉冪爜涓?`state`

#### Scenario: 鍥炶皟鍦板潃鏈櫥璁?
- **WHEN** 鎺堟潈璇锋眰鐨?`redirect_uri` 涓嶅湪璇ュ簲鐢ㄧ殑鐧昏鍒楄〃涓?- **THEN** 绯荤粺 MUST 鎷掔粷璇ユ巿鏉冭姹?- **AND** MUST NOT 鍒涘缓鐧诲綍鎬佹垨绛惧彂鎺堟潈鐮?
#### Scenario: 宸叉湁浼氳瘽蹇€熷洖璺?
- **WHEN** 宸茬櫥褰曠敤鎴峰啀娆¤闂?OAuth2 搴旂敤鎺堟潈鍏ュ彛
- **THEN** 绯荤粺 MUST 澶嶇敤宸叉湁鐧诲綍浼氳瘽
- **AND** MUST 鐩存帴鐢熸垚鎺堟潈鐮佸苟鍥炶烦鍒?SP 鍥炶皟鍦板潃

### Requirement: OAuth2 鎺堟潈鐮佸繀椤讳竴娆℃€т笖缁戝畾瀹㈡埛绔笌鍥炶烦鍦板潃

绯荤粺 SHALL 涓烘瘡娆＄櫥褰曞畬鎴愮鍙戜竴娆℃€х殑 OAuth2 鎺堟潈鐮侊紝骞惰缃煭鏈夋晥鏈熴€傚厬鎹㈡椂蹇呴』鏍￠獙鎺堟潈鐮佸瓨鍦ㄣ€佹湭杩囨湡銆佹湭琚娇鐢紝涓?`client_id` 涓?`redirect_uri` 涓庣鍙戞椂涓€鑷淬€傛巿鏉冪爜 MUST 鍦ㄩ娆℃垚鍔熷厬鎹㈠悗琚秷璐癸紝鍚庣画閲嶆斁 MUST 澶辫触銆?
#### Scenario: 鍚堟硶鍏戞崲鎺堟潈鐮?
- **WHEN** SP 浣跨敤鏈夋晥鎺堟潈鐮併€佸尮閰嶇殑瀹㈡埛绔嚟鎹笌鍥炶烦鍦板潃璇锋眰 token
- **THEN** 绯荤粺 MUST 娑堣垂璇ユ巿鏉冪爜骞惰繑鍥?access token
- **AND** 鍚屼竴鎺堟潈鐮佸啀娆′娇鐢ㄦ椂 MUST 杩斿洖 `invalid_grant`

#### Scenario: 璺ㄥ鎴风鍏戞崲鎺堟潈鐮?
- **WHEN** 涓€涓鎴风灏濊瘯鍏戞崲绛惧彂缁欏彟涓€涓鎴风鐨勬巿鏉冪爜
- **THEN** 绯荤粺 MUST 鎷掔粷鍏戞崲
- **AND** MUST NOT 杩斿洖 access token

#### Scenario: 鍥炶烦鍦板潃涓嶅尮閰?
- **WHEN** token 璇锋眰鎼哄甫鐨?`redirect_uri` 涓庢巿鏉冪爜绛惧彂鏃朵笉涓€鑷?- **THEN** 绯荤粺 MUST 鎷掔粷鍏戞崲
- **AND** MUST NOT 杩斿洖 access token

### Requirement: Token 绔偣蹇呴』鏀寔鏍囧噯瀹㈡埛绔璇佷笌鎺堟潈鐮佹ā寮?
绯荤粺 SHALL 鎻愪緵 OAuth2 token 绔偣锛屼粎鏀寔 `grant_type=authorization_code`銆傚鎴风鍑嵁 MUST 鏀寔璇锋眰鍙傛暟涓?HTTP Basic 涓ょ褰㈠紡锛涘鎴风 ID 鎴栧瘑閽ョ己澶便€侀敊璇椂 MUST 杩斿洖 `invalid_client`銆傛巿鏉冪爜鏃犳晥銆佽繃鏈熸垨宸蹭娇鐢ㄦ椂 MUST 杩斿洖 `invalid_grant`锛涗笉鏀寔鐨勬巿鏉冪被鍨?MUST 杩斿洖 `unsupported_grant_type`銆傞敊璇搷搴?MUST 浣跨敤 `error` 涓?`error_description` 瀛楁銆?
#### Scenario: 浣跨敤 HTTP Basic 璁よ瘉鍏戞崲 token

- **WHEN** SP 閫氳繃 HTTP Basic 鎼哄甫瀹㈡埛绔嚟鎹彁浜ゆ巿鏉冪爜
- **THEN** 绯荤粺 MUST 瀹屾垚瀹㈡埛绔璇佸苟杩斿洖 token
- **AND** MUST NOT 瑕佹眰瀹㈡埛绔湪琛ㄥ崟涓噸澶嶆彁浜ゅ嚟鎹?
#### Scenario: 瀹㈡埛绔瘑閽ラ敊璇?
- **WHEN** token 璇锋眰浣跨敤閿欒鐨?`client_secret`
- **THEN** 绯荤粺 MUST 杩斿洖 `invalid_client`
- **AND** MUST NOT 娑堣垂璇ユ巿鏉冪爜

#### Scenario: 涓嶆敮鎸佺殑鎺堟潈绫诲瀷

- **WHEN** token 璇锋眰浣跨敤 `authorization_code` 涔嬪鐨?`grant_type`
- **THEN** 绯荤粺 MUST 杩斿洖 `unsupported_grant_type`
- **AND** MUST NOT 杩斿洖 token

### Requirement: Token 鍝嶅簲蹇呴』鍖呭惈鏍囧噯 OAuth2 瀛楁

绯荤粺 SHALL 鍦ㄦ垚鍔熷厬鎹㈡椂杩斿洖 `access_token`銆乣token_type=Bearer` 涓?`expires_in`銆俛ccess token 鐨勬湁鏁堟湡 MUST 鏉ヨ嚜瀹夸富浜や粯鐨勫簲鐢ㄦ彃浠跺弬鏁帮紝骞?MUST 鍦ㄨ繃鏈熷悗鎷掔粷 userinfo 鏌ヨ銆?
#### Scenario: 鎴愬姛鍏戞崲杩斿洖 token

- **WHEN** 鎺堟潈鐮佸厬鎹㈡垚鍔?- **THEN** 鍝嶅簲 MUST 鍖呭惈 `access_token`銆乣token_type` 涓?`expires_in`
- **AND** access token MUST 璁板綍绛惧彂缁欏畠鐨勫鎴风涓庣敤鎴?
#### Scenario: 杩囨湡 access token

- **WHEN** SP 浣跨敤宸茶繃鏈熺殑 access token 鏌ヨ userinfo
- **THEN** 绯荤粺 MUST 杩斿洖 `invalid_token`
- **AND** MUST NOT 杩斿洖鐢ㄦ埛澹版槑

### Requirement: Userinfo 蹇呴』杩斿洖鐢ㄦ埛澹版槑

绯荤粺 SHALL 鎻愪緵 userinfo 绔偣锛屼娇鐢?Bearer access token 鏌ヨ token 瀵瑰簲鐢ㄦ埛骞惰繑鍥?OIDC 椋庢牸澹版槑銆傚０鏄?MUST 鑷冲皯鍖呭惈 `sub`銆乣preferred_username`銆乣name`銆乣email` 涓?`phone_number`銆傜己澶便€佹棤鏁堟垨杩囨湡 token MUST 杩斿洖 401 涓?`invalid_token`銆?
#### Scenario: 鍚堟硶 access token 鏌ヨ userinfo

- **WHEN** SP 浣跨敤鏈夋晥 Bearer token 璇锋眰 userinfo
- **THEN** 绯荤粺 MUST 杩斿洖璇ョ敤鎴风殑 `sub`銆乣preferred_username`銆乣name`銆乣email` 涓?`phone_number`
- **AND** `sub` MUST 涓庢巿鏉冪爜缁戝畾鐨勭敤鎴?UUID 涓€鑷?
#### Scenario: 缂哄け Bearer token

- **WHEN** userinfo 璇锋眰娌℃湁 `Authorization: Bearer` 澶?- **THEN** 绯荤粺 MUST 杩斿洖 401 涓?`invalid_token`
- **AND** MUST NOT 杩斿洖浠讳綍鐢ㄦ埛澹版槑

### Requirement: 鐜版湁 OAuth2 绔偣蹇呴』淇濇寔鍏煎

绯荤粺 SHALL 淇濈暀 `/oauth/authorize`銆乣/oauth/token` 涓?`/oidc/userinfo` 浣滀负 OAuth2 鎻掍欢鐨勫吋瀹圭鐐癸紝浣跨幇鏈夐潤鎬?SP 椤甸潰銆佽剼鏈笌鏂囨。鏃犻渶鍚屾鏀瑰啓鍗冲彲瀹屾垚鐧诲綍闂幆銆傚吋瀹圭鐐?MUST 浣跨敤涓庨€氱敤鍏ュ彛鐩稿悓鐨勫簲鐢ㄨВ鏋愩€佹巿鏉冪爜涓?token 鏍￠獙閫昏緫銆?
#### Scenario: 闈欐€?SP 瀹屾垚鐜版湁闂幆

- **WHEN** 鐜版湁闈欐€?SP 閫氳繃 `/oauth/authorize` 鍙戣捣鐧诲綍
- **THEN** 鐧诲綍瀹屾垚鍚?MUST 鍥炲埌 `/sp/callback` 骞舵惡甯︽巿鏉冪爜涓?`state`
- **AND** SP 閫氳繃 `/oauth/token` 涓?`/oidc/userinfo` MUST 鑳藉彇寰楃敤鎴峰０鏄?
#### Scenario: 鍏煎绔偣涓庨€氱敤鍏ュ彛涓嶄覆鐢ㄩ厤缃?
- **WHEN** 鍚屼竴搴旂敤鍒嗗埆閫氳繃 `/oauth/authorize` 涓?`/application/oauth2/authorize` 鍙戣捣鐧诲綍
- **THEN** 涓や釜鍏ュ彛 MUST 瑙ｆ瀽鍒板悓涓€涓簲鐢ㄥ疄渚?- **AND** MUST 浣跨敤鐩稿悓鐨勫鎴风涓庡洖璋冮厤缃?
### Requirement: OAuth2 鏁忔劅鏉愭枡涓嶅緱娉勯湶

绯荤粺 MUST NOT 鍦ㄥ搷搴斾綋銆侀敊璇俊鎭垨搴旂敤鏃ュ織涓緭鍑烘巿鏉冪爜銆乤ccess token銆乣client_secret` 鎴?`state`銆傞敊璇弿杩?MUST 鍙寘鍚綊涓€鍖栧師鍥狅紝涓嶅緱鍥炴樉璇锋眰涓殑鍑嵁鎴栨巿鏉冪爜銆?
#### Scenario: 鎺堟潈澶辫触鏃ュ織妫€鏌?
- **WHEN** OAuth2 鎺堟潈鎴?token 鍏戞崲鍥犱换鎰忓師鍥犲け璐?- **THEN** 搴旂敤鏃ュ織 MUST NOT 鍖呭惈鏈鎺堟潈鐮併€乤ccess token銆乣client_secret` 鎴?`state`

