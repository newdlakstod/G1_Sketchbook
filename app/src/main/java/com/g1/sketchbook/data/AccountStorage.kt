package com.g1.sketchbook.data

import android.content.Context
import android.content.SharedPreferences
import java.io.File

/**
 * 계정별 로컬 저장 위치. 예전엔 한 기기의 모든 계정이 같은 폴더를 썼고, 그래서 계정을 바꿔 로그인하면
 * 앞 계정의 그림이 그대로 보이고 새 계정의 백업으로 올라갔다(2026-12-31).
 *
 * 기존 파일은 **옮기거나 지우지 않는다** — 원래 위치(LEGACY)를 이 업데이트 뒤 처음 확인된 계정의
 * 것으로 못박아 두고, 그 밖의 계정만 새 위치(`accounts/{uid}`)를 쓴다.
 */
class AccountStorage private constructor(private val context: Context, private val scope: String) {
    val isLegacy: Boolean get() = scope == LEGACY
    val filesDir: File get() = if (isLegacy) context.filesDir else File(context.filesDir, "accounts/$scope").apply { mkdirs() }
    fun prefs(name: String): SharedPreferences =
        context.getSharedPreferences(if (isLegacy) name else "${name}_$scope", Context.MODE_PRIVATE)

    companion object {
        internal const val LEGACY = ""
        private const val PREFS = "g1_accounts"
        private const val KEY_LEGACY_OWNER = "legacy_owner"
        private const val KEY_ACTIVE = "active_uid"

        private fun registry(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        /** 로그인된 계정을 알게 될 때마다(앱 시작, 로그인 직후) 저장소를 만들기 **전에** 부른다. */
        fun activate(context: Context, uid: String) {
            val registry = registry(context)
            val edit = registry.edit().putString(KEY_ACTIVE, uid)
            if (registry.getString(KEY_LEGACY_OWNER, null) == null) edit.putString(KEY_LEGACY_OWNER, uid)
            edit.commit()
        }

        /** [uid]의 저장 위치. 생략하면 지금(로그아웃 상태면 마지막으로) 로그인한 계정. */
        fun of(context: Context, uid: String? = null): AccountStorage {
            val app = context.applicationContext ?: context
            val registry = registry(app)
            return AccountStorage(app, scopeFor(uid ?: registry.getString(KEY_ACTIVE, null), registry.getString(KEY_LEGACY_OWNER, null)))
        }

        internal fun scopeFor(uid: String?, legacyOwner: String?): String =
            if (uid == null || legacyOwner == null || uid == legacyOwner) LEGACY else uid
    }
}
