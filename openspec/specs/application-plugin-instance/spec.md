# application-plugin-instance Specification

## Purpose

瀹氫箟搴旂敤浣滀负鎻掍欢瀹炰緥鐨勬敞鍐屻€佽В鏋愩€侀粯璁ゅ簲鐢ㄤ笌鎻掍欢绉佹湁閰嶇疆杈圭晫锛屼娇鍚屼竴搴旂敤鎻掍欢鍙互鎵胯浇澶氫釜鐩镐簰闅旂鐨?SP 搴旂敤锛屽苟鐢辨彃浠惰В閲婂悇鑷崗璁厤缃€?

## Requirements

### Requirement: 搴旂敤蹇呴』鏄簲鐢ㄦ彃浠朵笅鐨勫疄渚?
绯荤粺 SHALL 灏嗘瘡涓簲鐢ㄦ敞鍐屼负鏌愪釜搴旂敤鎻掍欢涓嬬殑瀹炰緥銆傚疄渚?MUST 鍖呭惈绋冲畾鐨勫簲鐢ㄦ爣璇嗐€佸簲鐢ㄥ悕绉般€乣applicationPluginId`銆佸簲鐢ㄩ敭銆佹彃浠剁鏈夐厤缃笌鍚敤鐘舵€併€傚簲鐢ㄩ敭 MUST 鍦ㄥ悓涓€涓?`applicationPluginId` 涓嬪敮涓€锛屼笉鍚屾彃浠朵箣闂?MAY 澶嶇敤鐩稿悓鐨勫簲鐢ㄩ敭銆?
#### Scenario: 鍚屼竴鎻掍欢閰嶇疆澶氫釜搴旂敤

- **WHEN** 绯荤粺涓哄悓涓€ OIDC 鎻掍欢娉ㄥ唽涓や釜搴旂敤骞跺垎鍒厤缃笉鍚岀殑瀹㈡埛绔瘑閽ヤ笌鍥炶皟鍦板潃
- **THEN** 涓や釜搴旂敤 MUST 鑳界嫭绔嬪彂璧锋巿鏉冧笌瀹屾垚 token 浜ゆ崲
- **AND** 涓€涓簲鐢ㄧ殑閰嶇疆 MUST NOT 琚彟涓€涓簲鐢ㄤ娇鐢?
#### Scenario: 涓嶅悓鎻掍欢澶嶇敤搴旂敤閿?
- **WHEN** OAuth2 搴旂敤涓?OIDC 搴旂敤浣跨敤鐩稿悓鐨?`client_id`
- **THEN** 绯荤粺 MUST 鑳芥寜 `applicationPluginId` 鍜屽簲鐢ㄩ敭鍒嗗埆瑙ｆ瀽鍒板悇鑷殑搴旂敤瀹炰緥
- **AND** MUST NOT 鍙戠敓璺ㄦ彃浠朵覆鐢?
### Requirement: 鎻掍欢绉佹湁閰嶇疆蹇呴』涓庡簲鐢ㄥ疄渚嬬粦瀹?
绯荤粺 SHALL 灏嗘彃浠剁鏈夐厤缃繚瀛樺湪搴旂敤瀹炰緥鐨?`application_plugin_attributes` 涓紝骞剁敱瀵瑰簲鎻掍欢瑙ｉ噴銆傚涓?MUST NOT 浠ュ崗璁鏈夎涔夎В閲?attributes锛汳UST NOT 鍦ㄥ叕寮€鎺堟潈鍝嶅簲鎴栧簲鐢ㄦ棩蹇椾腑杩斿洖 attributes锛涘彈淇＄鐞嗛潰 MAY 杩斿洖 schema 娲剧敓鐨勫瓧娈电骇瑙嗗浘锛屼絾瀵嗛挜瀛楁 MUST 鍙繑鍥為厤缃姸鎬併€?
#### Scenario: 鍏紑鎺堟潈闈笉娉勯湶瀹㈡埛绔瘑閽?
- **WHEN** 瀹㈡埛绔彂璧?OAuth2 鎴?OIDC 鎺堟潈
- **THEN** 鍝嶅簲 MUST NOT 鍖呭惈 `application_plugin_attributes` 鎴栧叾涓殑 `client_secret`
- **AND** 閿欒鍝嶅簲 MUST NOT 鍥炴樉璇ュ簲鐢ㄩ厤缃唴瀹?
#### Scenario: 鎻掍欢閰嶇疆缂哄け鎴栭潪娉?
- **WHEN** 搴旂敤瀹炰緥鐨?attributes 缂哄皯璇ユ彃浠惰姹傜殑閰嶇疆鎴栨牸寮忛潪娉?- **THEN** 绯荤粺 MUST 鎷掔粷璇ュ簲鐢ㄧ殑鎺堟潈璇锋眰
- **AND** 閿欒鍝嶅簲 MUST NOT 娉勯湶 attributes 鍐呭

### Requirement: 搴旂敤蹇呴』鍙寜鎻掍欢鏍囪瘑涓庡簲鐢ㄩ敭瑙ｆ瀽

绯荤粺 SHALL 鎻愪緵鎸?`applicationPluginId` 涓庡簲鐢ㄩ敭鏌ヨ搴旂敤瀹炰緥鐨勫涓昏兘鍔涳紝渚涙彃浠跺湪鎺堟潈鍏ュ彛瑙ｆ瀽鐩爣搴旂敤銆傚涓?MUST 鍙繑鍥炲凡鍚敤鐨勫簲鐢紱鏈懡涓椂 MUST 杩斿洖绌虹粨鏋滆€屼笉鏄垱寤哄簲鐢ㄦ垨鍥為€€鍒伴粯璁ゅ簲鐢ㄣ€?
#### Scenario: 鎸?client_id 瑙ｆ瀽 OIDC 搴旂敤

- **WHEN** OIDC 鎻掍欢浠?`client_id` 浣滀负搴旂敤閿煡璇㈠簲鐢?- **THEN** 瀹夸富 MUST 杩斿洖鍚屼竴鎻掍欢涓嬪尮閰嶈閿殑鍚敤搴旂敤
- **AND** 鎻掍欢 MUST 浣跨敤璇ュ疄渚嬬殑閰嶇疆鏍￠獙鍥炶皟鍦板潃涓庡鎴风鍑嵁

#### Scenario: 鏈煡搴旂敤閿?
- **WHEN** 鎺堟潈璇锋眰鎼哄甫鏈櫥璁扮殑 `client_id`
- **THEN** 绯荤粺 MUST 鎷掔粷璇ユ巿鏉冭姹?- **AND** MUST NOT 鍥為€€鍒伴粯璁ゅ簲鐢ㄦ垨鍏朵粬搴旂敤

### Requirement: 鍋滅敤搴旂敤蹇呴』鎷掔粷鎺堟潈

绯荤粺 SHALL 鍦ㄨВ鏋愬簲鐢ㄦ椂鏍￠獙鍚敤鐘舵€併€傚凡鍋滅敤鐨勫簲鐢?MUST NOT 鍙戣捣鏂扮殑鎺堟潈锛屼篃 MUST NOT 浣跨敤宸叉湁鐧诲綍鎬佸畬鎴愬洖璺炽€?
#### Scenario: 鍋滅敤搴旂敤鍙戣捣鎺堟潈

- **WHEN** 瀹㈡埛绔娇鐢ㄥ凡鍋滅敤搴旂敤鐨?`client_id` 璁块棶鎺堟潈鍏ュ彛
- **THEN** 绯荤粺 MUST 鎷掔粷璇ヨ姹?- **AND** MUST NOT 鍒涘缓鐧诲綍鎬佹垨绛惧彂鎺堟潈鐮?
#### Scenario: 搴旂敤鍦ㄧ櫥褰曡繃绋嬩腑琚仠鐢?
- **WHEN** 鐧诲綍瀹屾垚鏃舵墍灞炲簲鐢ㄥ凡琚仠鐢?- **THEN** 绯荤粺 MUST 鎷掔粷鐢熸垚璺ㄧ珯璺宠浆鎸囦护
- **AND** MUST NOT 寤虹珛鏂扮殑鐧诲綍浼氳瘽鎴栫鍙戝崗璁嚟鎹?
### Requirement: 榛樿搴旂敤蹇呴』鏀寔鏃?SP 鐨勭洿鎺ョ櫥褰?
绯荤粺 SHALL 鍏佽鏍囪涓€涓惎鐢ㄧ殑搴旂敤涓洪粯璁ゅ簲鐢ㄣ€傛湭鎼哄甫 SP 鎺堟潈涓婁笅鏂囩殑鐩存帴鐧诲綍 MUST 浣跨敤榛樿搴旂敤锛涢粯璁ゅ簲鐢ㄤ笉瀛樺湪鎴栧凡鍋滅敤鏃?MUST 杩斿洖鏄庣‘鐨勫け璐ワ紝鑰屼笉鏄潤榛橀€夋嫨浠绘剰搴旂敤銆?
#### Scenario: 鐩存帴鎵撳紑鐧诲綍椤?
- **WHEN** 鐢ㄦ埛鍦ㄦ病鏈?SP 鎺堟潈涓婁笅鏂囩殑鎯呭喌涓嬫墦寮€鐧诲綍椤?- **THEN** 绯荤粺 MUST 浣跨敤榛樿搴旂敤鍒涘缓鐧诲綍鎬?- **AND** 鐧诲綍瀹屾垚鍚?MUST 鐢遍粯璁ゅ簲鐢ㄦ墍灞炴彃浠剁敓鎴愬洖璺虫寚浠?
#### Scenario: 榛樿搴旂敤涓嶅彲鐢?
- **WHEN** 榛樿搴旂敤涓嶅瓨鍦ㄣ€佸凡鍋滅敤鎴栨墍灞炴彃浠舵湭娉ㄥ唽
- **THEN** 绯荤粺 MUST 鎷掔粷鍒涘缓鐧诲綍鎬?- **AND** MUST NOT 鍥為€€鍒板叾浠栧簲鐢ㄦ垨鎻掍欢

### Requirement: 搴旂敤娉ㄥ唽鏉ユ簮蹇呴』鍞竴

绯荤粺 SHALL 浠ラ€氱敤 `application` 娉ㄥ唽琛ㄤ綔涓哄敮涓€搴旂敤鏌ヨ鏉ユ簮銆備富妯″潡 MUST NOT 璇诲彇鏃?`oauth_application` 琛ㄦ潵瑙ｆ瀽搴旂敤锛涙棫琛ㄦ暟鎹?MUST NOT 褰卞搷鏂版巿鏉冩祦绋嬨€傛紨绀哄簲鐢?MUST 閫氳繃閫氱敤搴旂敤绉嶅瓙閲嶅缓銆?
#### Scenario: 鏃ц〃瀛樺湪浣嗘湭琚鍙?
- **WHEN** 鏈湴鏁版嵁搴撲粛淇濈暀鏃?`oauth_application` 琛?- **THEN** 鏂版巿鏉冩祦绋?MUST 鍙娇鐢ㄩ€氱敤 `application` 娉ㄥ唽琛?- **AND** 鏃ц〃琛?MUST NOT 鏀瑰彉搴旂敤瑙ｆ瀽缁撴灉

#### Scenario: 鍏ㄦ柊鏁版嵁搴撳惎鍔?
- **WHEN** 搴旂敤杩炴帴涓€涓病鏈夋棫琛ㄦ暟鎹殑鏂版暟鎹簱骞跺惎鍔?- **THEN** 婕旂ず搴旂敤 MUST 浠庨€氱敤搴旂敤绉嶅瓙鍒濆鍖?- **AND** 鐜版湁闈欐€?SP 鐨?OAuth2 闂幆 MUST 浠嶇劧鍙敤

