# oidc-application-plugin Specification

## Purpose

瀹氫箟 OIDC 搴旂敤浣滀负鐙珛搴旂敤鎻掍欢鏃剁殑 discovery銆丣WKS銆佹巿鏉冪爜銆乣id_token`銆乼oken銆乽serinfo 涓庣湡瀹?SP 鑱旇皟琛屼负锛屼娇 identity-hub 鍙互浣滀负鏍囧噯 OIDC Provider 琚閮?SP 鎺ュ叆銆?

## Requirements

### Requirement: OIDC Discovery 蹇呴』鍙戝竷绋冲畾 issuer 涓庣鐐?
绯荤粺 SHALL 鎻愪緵 `GET /.well-known/openid-configuration`銆傛枃妗?MUST 鍖呭惈涓?SP 閰嶇疆瀹屽叏涓€鑷寸殑 `issuer`锛屼互鍙?`authorization_endpoint`銆乣token_endpoint`銆乣jwks_uri`銆乣userinfo_endpoint`銆乣response_types_supported`銆乣subject_types_supported`銆乣id_token_signing_alg_values_supported`銆乣scopes_supported`銆乣grant_types_supported` 涓?`token_endpoint_auth_methods_supported`銆傛巿鏉冪鐐?MUST 鎸囧悜涓绘ā鍧楃殑閫氱敤搴旂敤鎺堟潈鍏ュ彛銆?
#### Scenario: SP 鍚姩鏃舵媺鍙?Discovery

- **WHEN** OIDC SP 浣跨敤 `http://localhost:9001` 浣滀负 issuer 鎷夊彇 discovery
- **THEN** 绯荤粺 MUST 杩斿洖鍚堟硶 JSON
- **AND** `issuer` MUST 绮剧‘绛変簬 `http://localhost:9001`
- **AND** 鏂囨。涓殑 token銆丣WKS 涓?userinfo 鍦板潃 MUST 鍙闂?
#### Scenario: Discovery 澹版槑鎺堟潈绔偣

- **WHEN** SP 璇诲彇 discovery 鐨?`authorization_endpoint`
- **THEN** 璇ュ湴鍧€ MUST 鎸囧悜 `/application/oidc/authorize`
- **AND** SP 鎼哄甫 OIDC 鍙傛暟璁块棶璇ュ湴鍧€鏃?MUST 杩涘叆閫氱敤搴旂敤鎺堟潈娴佺▼

### Requirement: OIDC 鎺堟潈璇锋眰蹇呴』鏍￠獙 response_type銆乷penid scope銆乶once 涓庡洖璋冨湴鍧€

绯荤粺 SHALL 鍙帴鍙?Authorization Code 妯″紡銆傛巿鏉冭姹?MUST 鍖呭惈 `response_type=code`銆乣client_id`銆佸凡鐧昏鐨?`redirect_uri`銆佸寘鍚?`openid` 鐨?`scope` 涓?`nonce`銆備换涓€鏉′欢涓嶆弧瓒虫椂 MUST 鎷掔粷鎺堟潈锛屼笖 MUST NOT 鍒涘缓鐧诲綍鎬佹垨绛惧彂鎺堟潈鐮併€?
#### Scenario: 鍚堟硶 OIDC 鎺堟潈璇锋眰

- **WHEN** SP 鎼哄甫 `response_type=code`銆乣scope=openid profile email`銆乣state`銆乣nonce` 涓庡凡鐧昏鍥炶皟鍦板潃鍙戣捣鎺堟潈
- **THEN** 绯荤粺 MUST 鍒涘缓缁戝畾璇?OIDC 搴旂敤鐨勭櫥褰曟€?- **AND** MUST 淇濈暀 `state`銆乣scope` 涓?`nonce` 渚涚櫥褰曞畬鎴愪娇鐢?
#### Scenario: 缂哄皯 openid scope

- **WHEN** 鎺堟潈璇锋眰鐨?`scope` 涓嶅寘鍚?`openid`
- **THEN** 绯荤粺 MUST 鎷掔粷璇ヨ姹?- **AND** MUST NOT 绛惧彂 `id_token`

#### Scenario: 缂哄皯 nonce

- **WHEN** OIDC 鎺堟潈璇锋眰娌℃湁鎼哄甫 `nonce`
- **THEN** 绯荤粺 MUST 鎷掔粷璇ヨ姹?- **AND** MUST NOT 鍒涘缓鐧诲綍鎬?
#### Scenario: 鍥炶皟鍦板潃鏈櫥璁?
- **WHEN** 鎺堟潈璇锋眰鐨?`redirect_uri` 涓嶅湪璇?OIDC 搴旂敤鐨勭櫥璁板垪琛ㄤ腑
- **THEN** 绯荤粺 MUST 鎷掔粷璇ヨ姹?- **AND** MUST NOT 鍒涘缓鐧诲綍鎬佹垨绛惧彂鎺堟潈鐮?
### Requirement: OIDC 鎺堟潈鐮佸繀椤荤粦瀹?nonce銆乻cope銆佸鎴风涓庣敤鎴?
绯荤粺 SHALL 涓烘瘡娆?OIDC 鐧诲綍瀹屾垚绛惧彂涓€娆℃€ф巿鏉冪爜锛屽苟璁剧疆鐭湁鏁堟湡銆傛巿鏉冪爜 MUST 缁戝畾瀹㈡埛绔?ID銆佺敤鎴?UUID銆佸洖璺冲湴鍧€銆乣state`銆乣scope` 涓?`nonce`銆傛巿鏉冪爜 MUST 鍦ㄩ娆℃垚鍔熷厬鎹㈠悗琚秷璐癸紝杩囨湡鎴栭噸鏀?MUST 杩斿洖 `invalid_grant`銆?
#### Scenario: 鍚堟硶鍏戞崲 OIDC 鎺堟潈鐮?
- **WHEN** SP 浣跨敤鏈夋晥鎺堟潈鐮併€佸尮閰嶇殑瀹㈡埛绔嚟鎹笌鍥炶烦鍦板潃璇锋眰 token
- **THEN** 绯荤粺 MUST 娑堣垂璇ユ巿鏉冪爜
- **AND** MUST 浣跨敤绛惧彂鏃朵繚瀛樼殑 `nonce` 涓?`scope` 鐢熸垚 `id_token`

#### Scenario: 閲嶆斁宸叉秷璐圭殑鎺堟潈鐮?
- **WHEN** SP 灏濊瘯鍐嶆浣跨敤宸茬粡鍏戞崲杩囩殑 OIDC 鎺堟潈鐮?- **THEN** 绯荤粺 MUST 杩斿洖 `invalid_grant`
- **AND** MUST NOT 鍐嶆绛惧彂 token 鎴?`id_token`

#### Scenario: 鎺堟潈鐮佽繃鏈?
- **WHEN** SP 鍦ㄦ巿鏉冪爜鏈夋晥鏈熶箣鍚庡彂璧?token 鍏戞崲
- **THEN** 绯荤粺 MUST 杩斿洖 `invalid_grant`
- **AND** MUST NOT 杩斿洖浠讳綍浠ょ墝

### Requirement: OIDC Token 绔偣蹇呴』绛惧彂 access_token 涓?id_token

绯荤粺 SHALL 鎻愪緵 OIDC token 绔偣锛屾敮鎸?`grant_type=authorization_code` 涓?`client_secret_basic` / `client_secret_post` 瀹㈡埛绔璇併€傛垚鍔熷搷搴?MUST 鍖呭惈 `access_token`銆乣token_type=Bearer`銆乣expires_in` 涓?`id_token`銆俙id_token` MUST 浣跨敤 RS256 绛惧悕锛屽苟鍖呭惈 `iss`銆乣sub`銆乣aud`銆乣exp`銆乣iat` 涓庤姹備腑鐨?`nonce`锛沗aud` MUST 绛変簬瀹㈡埛绔?ID锛宍sub` MUST 绛変簬鐧诲綍鐢ㄦ埛 UUID銆?
#### Scenario: 鎴愬姛鍏戞崲杩斿洖鍙獙绛剧殑 id_token

- **WHEN** SP 浣跨敤鏈夋晥鎺堟潈鐮佷笌瀹㈡埛绔嚟鎹姹?token
- **THEN** 鍝嶅簲 MUST 鍖呭惈 access token 涓?RS256 `id_token`
- **AND** SP MUST 鑳戒娇鐢?discovery 鎸囧悜鐨?JWKS 楠岃瘉 `id_token` 绛惧悕
- **AND** `id_token` 鐨?`nonce` MUST 涓庢巿鏉冭姹備竴鑷?
#### Scenario: 瀹㈡埛绔瘑閽ラ敊璇?
- **WHEN** token 璇锋眰浣跨敤閿欒鐨勫鎴风瀵嗛挜
- **THEN** 绯荤粺 MUST 杩斿洖 `invalid_client`
- **AND** MUST NOT 娑堣垂鎺堟潈鐮佹垨绛惧彂 `id_token`

#### Scenario: 涓嶆敮鎸佺殑鎺堟潈绫诲瀷

- **WHEN** token 璇锋眰浣跨敤 `authorization_code` 涔嬪鐨?`grant_type`
- **THEN** 绯荤粺 MUST 杩斿洖 `unsupported_grant_type`
- **AND** MUST NOT 杩斿洖浠讳綍浠ょ墝

### Requirement: JWKS 蹇呴』鍙戝竷褰撳墠绛惧悕鍏挜

绯荤粺 SHALL 鎻愪緵 JWKS 绔偣锛屽彂甯冨綋鍓?`id_token` 绛惧悕鍏挜銆傚叕閽?MUST 鍖呭惈 `kty=RSA`銆乣use=sig`銆乣kid` 涓?`alg=RS256`锛屼笖 MUST NOT 鍖呭惈绉侀挜鏉愭枡銆俙id_token` 鐨?`kid` MUST 涓?JWKS 涓殑鍏挜涓€鑷淬€?
#### Scenario: SP 閫氳繃 JWKS 楠岀

- **WHEN** SP 鎷夊彇 discovery 涓殑 JWKS 鍦板潃
- **THEN** 鍝嶅簲 MUST 鍖呭惈鍙敤浜庨獙璇?`id_token` 鐨?RSA 鍏挜
- **AND** MUST NOT 杩斿洖绉侀挜鍙傛暟

#### Scenario: 瀵嗛挜鏍囪瘑鍖归厤

- **WHEN** SP 浣跨敤 JWKS 楠岃瘉 `id_token`
- **THEN** `id_token` 澶撮儴鐨?`kid` MUST 瀵瑰簲 JWKS 涓殑涓€涓叕閽?- **AND** 绛惧悕 MUST 楠岃瘉閫氳繃

### Requirement: OIDC Userinfo 蹇呴』涓?id_token 鐨?sub 涓€鑷?
绯荤粺 SHALL 鎻愪緵 userinfo 绔偣锛屼娇鐢?Bearer access token 杩斿洖鐢ㄦ埛澹版槑銆傚搷搴?MUST 鑷冲皯鍖呭惈 `sub`銆乣preferred_username`銆乣name`銆乣email` 涓?`phone_number`锛屼笖 `sub` MUST 涓庡悓涓€鐧诲綍绛惧彂鐨?`id_token` 涓€鑷淬€傜己澶便€佹棤鏁堟垨杩囨湡 token MUST 杩斿洖 401 涓?`invalid_token`銆?
#### Scenario: 鍚堟硶 token 鏌ヨ userinfo

- **WHEN** SP 浣跨敤鏈夋晥 Bearer access token 璇锋眰 userinfo
- **THEN** 绯荤粺 MUST 杩斿洖 `sub`銆乣preferred_username`銆乣name`銆乣email` 涓?`phone_number`
- **AND** `sub` MUST 涓?`id_token` 涓殑 `sub` 涓€鑷?
#### Scenario: 鏃犳晥 access token

- **WHEN** userinfo 璇锋眰浣跨敤涓嶅瓨鍦ㄣ€佸凡杩囨湡鎴栧睘浜庡叾浠栧鎴风鐨?token
- **THEN** 绯荤粺 MUST 杩斿洖 401 涓?`invalid_token`
- **AND** MUST NOT 杩斿洖鐢ㄦ埛澹版槑

### Requirement: OIDC 搴旂敤蹇呴』鑳戒笌鐪熷疄 SP 瀹屾垚鐧诲綍

绯荤粺 SHALL 鑳戒綔涓?OIDC Provider 涓?`login-boot-sample` 瀹屾垚鐪熷疄鐧诲綍銆俰dentity-hub MUST 鍦?`http://localhost:9001` 鎻愪緵 discovery 涓?OIDC 绔偣锛泂ample MUST 浣跨敤璇?issuer 涓庣櫥璁扮殑鍥炶皟鍦板潃瀹屾垚鍚姩銆佹巿鏉冦€乼oken銆乣id_token` 楠岃瘉銆乽serinfo 涓庢湰鍦扮敤鎴锋槧灏勩€?
#### Scenario: sample 瀹屾垚 OIDC 鐧诲綍

- **WHEN** identity-hub 宸插惎鍔紝sample 浣跨敤 `http://localhost:9001` 浣滀负 issuer 鍚姩骞惰闂?OIDC 鐧诲綍鍏ュ彛
- **THEN** sample MUST 鑳芥媺鍙?discovery 骞惰烦杞埌 identity-hub 鐧诲綍椤?- **AND** 浣跨敤 `admin / admin123` 瀹屾垚鐧诲綍鍚?MUST 鍥炲埌 sample 骞跺缓绔嬫湰鍦颁細璇?- **AND** sample 鐨?`/api/me` MUST 杩斿洖 `admin`

#### Scenario: 宸茬櫥褰曠敤鎴峰啀娆¤繘鍏?OIDC 搴旂敤

- **WHEN** identity-hub 宸叉湁鏈夋晥鐧诲綍浼氳瘽锛岀敤鎴峰啀娆′粠 sample 鍙戣捣 OIDC 鐧诲綍
- **THEN** 绯荤粺 MUST 澶嶇敤浼氳瘽骞剁洿鎺ョ鍙戞巿鏉冪爜
- **AND** sample MUST 鏃犻渶鍐嶆杈撳叆瀵嗙爜鍗冲彲瀹屾垚鐧诲綍

### Requirement: OIDC 鏁忔劅鏉愭枡涓嶅緱娉勯湶

绯荤粺 MUST NOT 鍦ㄥ搷搴斾綋銆侀敊璇俊鎭垨搴旂敤鏃ュ織涓緭鍑?`id_token`銆乤ccess token銆乣client_secret`銆佹巿鏉冪爜銆乣nonce` 鎴?`state`銆傞敊璇弿杩?MUST 鍙寘鍚綊涓€鍖栧師鍥狅紝涓嶅緱鍥炴樉璇锋眰涓殑鍗忚鏉愭枡銆?
#### Scenario: OIDC 澶辫触鏃ュ織妫€鏌?
- **WHEN** OIDC 鎺堟潈銆乼oken 鍏戞崲鎴?userinfo 鏌ヨ鍥犱换鎰忓師鍥犲け璐?- **THEN** 搴旂敤鏃ュ織 MUST NOT 鍖呭惈鏈 `id_token`銆乤ccess token銆乣client_secret`銆佹巿鏉冪爜銆乣nonce` 鎴?`state`

