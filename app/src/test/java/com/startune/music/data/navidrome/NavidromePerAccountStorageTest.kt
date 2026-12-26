package com.startune.music.data.navidrome

import com.google.common.truth.Truth.assertThat
import com.startune.music.data.navidrome.model.NavidromeAuthMethod
import com.startune.music.data.navidrome.model.NavidromeCredentials
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Files
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class NavidromePerAccountStorageTest {

    /** AES-GCM with one key per account and the account id as authenticated data. */
    private class FakeAccountCipher : NavidromeAccountCipher {
        val keys = mutableMapOf<String, SecretKey>()
        var failEncryptFor: String? = null

        override fun encrypt(accountId: String, plaintext: ByteArray): ByteArray {
            check(accountId != failEncryptFor) { "Simulated encrypt failure" }
            val key = keys.getOrPut(accountId) {
                KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            }
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.updateAAD(accountId.toByteArray(Charsets.UTF_8))
            return iv + cipher.doFinal(plaintext)
        }

        override fun decrypt(accountId: String, ciphertext: ByteArray): ByteArray {
            val key = keys[accountId] ?: error("Key missing for $accountId")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                key,
                GCMParameterSpec(128, ciphertext.copyOfRange(0, 12))
            )
            cipher.updateAAD(accountId.toByteArray(Charsets.UTF_8))
            return cipher.doFinal(ciphertext.copyOfRange(12, ciphertext.size))
        }

        override fun deleteKey(accountId: String) {
            keys.remove(accountId)
        }
    }

    private fun record(
        serverUrl: String,
        username: String,
        legacyIds: Boolean = false,
        customName: String? = null,
        lastFullSyncTime: Long = 0L
    ) = NavidromeAccountRecord(
        credentials = NavidromeCredentials(serverUrl, username, "secret-$username"),
        authMethod = NavidromeAuthMethod.TOKEN,
        customName = customName,
        legacyIds = legacyIds,
        lastFullSyncTime = lastFullSyncTime,
        musicFolderIds = setOf("flac"),
        addedAt = 42L
    )

    private fun withStorageDir(block: (File) -> Unit) {
        val dir = Files.createTempDirectory("navidrome-account-storage-test").toFile()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun entryFile(dir: File, accountId: String) =
        File(dir, "account_$accountId.bin")

    @Test
    fun `migration from the old single file format writes one entry per account`() {
        withStorageDir { dir ->
            val cipher = FakeAccountCipher()
            val storage = NavidromePerAccountStorage(dir, cipher)
            // The old format: every account in one accounts_v1 JSON array.
            val legacyJson = NavidromeAccountCodec.encode(
                listOf(
                    record("https://home.example.com", "iqbal", legacyIds = true),
                    record("https://other.example.com", "iqbal")
                )
            )
            val legacyAccounts = NavidromeAccountCodec.decode(legacyJson)

            assertThat(storage.migrate(legacyAccounts)).isTrue()

            val loaded = NavidromePerAccountStorage(dir, cipher).load()
            assertThat(loaded.accounts).containsExactlyElementsIn(legacyAccounts).inOrder()
            assertThat(loaded.corruptAccounts).isEmpty()
            legacyAccounts.forEach { account ->
                assertThat(entryFile(dir, account.id).isFile).isTrue()
                assertThat(entryFile(dir, account.id).readText(Charsets.ISO_8859_1))
                    .doesNotContain("secret-")
            }
            // The plain index carries hints only, never a secret.
            val index = File(dir, "index_v1.json").readText()
            assertThat(index).doesNotContain("secret-")
            assertThat(index).contains("home.example.com")
        }
    }

    @Test
    fun `migration re-run is a no-op and never overwrites a newer entry`() {
        withStorageDir { dir ->
            val cipher = FakeAccountCipher()
            val storage = NavidromePerAccountStorage(dir, cipher)
            val legacy = record(
                "https://home.example.com",
                "iqbal",
                legacyIds = true,
                lastFullSyncTime = 100L
            )
            assertThat(storage.migrate(listOf(legacy))).isTrue()
            // The account moves on after migration, then a crash leftover of the old
            // file makes the next launch run the migration again with stale data.
            val newer = legacy.copy(customName = "Home", lastFullSyncTime = 200L)
            storage.writeAccount(newer)

            assertThat(storage.migrate(listOf(legacy))).isTrue()
            assertThat(NavidromePerAccountStorage(dir, cipher).load().accounts)
                .containsExactly(newer)
        }
    }

    @Test
    fun `a failed migration verifies false and a retry completes it`() {
        withStorageDir { dir ->
            val cipher = FakeAccountCipher()
            val storage = NavidromePerAccountStorage(dir, cipher)
            val first = record("https://home.example.com", "iqbal", legacyIds = true)
            val second = record("https://other.example.com", "iqbal")
            cipher.failEncryptFor = second.id

            // The caller keeps the legacy file on false, so nothing is lost.
            assertThat(storage.migrate(listOf(first, second))).isFalse()
            val partial = NavidromePerAccountStorage(dir, cipher).load()
            assertThat(partial.accounts).containsExactly(first)

            cipher.failEncryptFor = null
            assertThat(storage.migrate(listOf(first, second))).isTrue()
            val loaded = NavidromePerAccountStorage(dir, cipher).load()
            assertThat(loaded.accounts).containsExactly(first, second).inOrder()
            assertThat(loaded.corruptAccounts).isEmpty()
        }
    }

    @Test
    fun `corruption of one account leaves the others intact`() {
        withStorageDir { dir ->
            val cipher = FakeAccountCipher()
            val storage = NavidromePerAccountStorage(dir, cipher)
            val accounts = listOf(
                record("https://home.example.com", "iqbal", legacyIds = true),
                record(
                    "https://other.example.com",
                    "iqbal",
                    customName = "Other server"
                ),
                record("https://third.example.com", "someone")
            )
            accounts.forEach { storage.writeAccount(it) }

            val corruptFile = entryFile(dir, accounts[1].id)
            val bytes = corruptFile.readBytes()
            bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0xFF).toByte()
            corruptFile.writeBytes(bytes)

            val loaded = NavidromePerAccountStorage(dir, cipher).load()
            assertThat(loaded.accounts)
                .containsExactly(accounts[0], accounts[2]).inOrder()
            assertThat(loaded.corruptAccounts.map { it.id })
                .containsExactly(accounts[1].id)
            // Index hints still name the corrupt account for the UI.
            assertThat(loaded.corruptAccounts.single().displayName)
                .isEqualTo("Other server")
            assertThat(loaded.corruptAccounts.single().serverHost)
                .isEqualTo("other.example.com")
        }
    }

    @Test
    fun `a missing entry or lost key corrupts only that account`() {
        withStorageDir { dir ->
            val cipher = FakeAccountCipher()
            val storage = NavidromePerAccountStorage(dir, cipher)
            val first = record("https://home.example.com", "iqbal", legacyIds = true)
            val second = record("https://other.example.com", "iqbal")
            val third = record("https://third.example.com", "someone")
            listOf(first, second, third).forEach { storage.writeAccount(it) }
            entryFile(dir, first.id).delete()
            cipher.deleteKey(second.id)

            val loaded = NavidromePerAccountStorage(dir, cipher).load()
            assertThat(loaded.accounts).containsExactly(third)
            assertThat(loaded.corruptAccounts.map { it.id })
                .containsExactly(first.id, second.id).inOrder()
            assertThat(loaded.corruptAccounts.first().legacyIds).isTrue()
        }
    }

    @Test
    fun `removing a corrupt account deletes its entry key and hint only`() {
        withStorageDir { dir ->
            val cipher = FakeAccountCipher()
            val storage = NavidromePerAccountStorage(dir, cipher)
            val healthy = record("https://home.example.com", "iqbal", legacyIds = true)
            val corrupt = record("https://other.example.com", "iqbal")
            storage.writeAccount(healthy)
            storage.writeAccount(corrupt)
            entryFile(dir, corrupt.id).writeBytes(byteArrayOf(1, 2, 3))

            val before = NavidromePerAccountStorage(dir, cipher).load()
            assertThat(before.corruptAccounts.map { it.id })
                .containsExactly(corrupt.id)

            NavidromePerAccountStorage(dir, cipher).removeAccount(corrupt.id)

            val loaded = NavidromePerAccountStorage(dir, cipher).load()
            assertThat(loaded.accounts).containsExactly(healthy)
            assertThat(loaded.corruptAccounts).isEmpty()
            assertThat(entryFile(dir, corrupt.id).exists()).isFalse()
            assertThat(cipher.keys.keys).containsExactly(healthy.id)
            assertThat(File(dir, "index_v1.json").readText())
                .doesNotContain(corrupt.id)
        }
    }

    @Test
    fun `a lost or corrupt index is rebuilt from the account entries`() {
        withStorageDir { dir ->
            val cipher = FakeAccountCipher()
            val storage = NavidromePerAccountStorage(dir, cipher)
            val accounts = listOf(
                record("https://home.example.com", "iqbal", legacyIds = true),
                record("https://other.example.com", "iqbal")
            )
            accounts.forEach { storage.writeAccount(it) }

            File(dir, "index_v1.json").writeText("not json")
            val loaded = NavidromePerAccountStorage(dir, cipher).load()
            assertThat(loaded.accounts.map { it.id })
                .containsExactlyElementsIn(accounts.map { it.id })
            assertThat(loaded.corruptAccounts).isEmpty()
            // The index was healed, hints included.
            assertThat(File(dir, "index_v1.json").readText())
                .contains("home.example.com")

            File(dir, "index_v1.json").delete()
            val rediscovered = NavidromePerAccountStorage(dir, cipher).load()
            assertThat(rediscovered.accounts.map { it.id })
                .containsExactlyElementsIn(accounts.map { it.id })
        }
    }

    @Test
    fun `swapped entries do not decrypt as each other`() {
        withStorageDir { dir ->
            val cipher = FakeAccountCipher()
            val storage = NavidromePerAccountStorage(dir, cipher)
            val first = record("https://home.example.com", "iqbal", legacyIds = true)
            val second = record("https://other.example.com", "iqbal")
            val third = record("https://third.example.com", "someone")
            listOf(first, second, third).forEach { storage.writeAccount(it) }
            val firstBytes = entryFile(dir, first.id).readBytes()
            entryFile(dir, first.id).writeBytes(entryFile(dir, second.id).readBytes())
            entryFile(dir, second.id).writeBytes(firstBytes)

            val loaded = NavidromePerAccountStorage(dir, cipher).load()
            assertThat(loaded.accounts).containsExactly(third)
            assertThat(loaded.corruptAccounts.map { it.id })
                .containsExactly(first.id, second.id).inOrder()
        }
    }

    @Test
    fun `signing in again heals a corrupt entry in place`() {
        withStorageDir { dir ->
            val cipher = FakeAccountCipher()
            val storage = NavidromePerAccountStorage(dir, cipher)
            val account = record("https://home.example.com", "iqbal", legacyIds = true)
            storage.writeAccount(account)
            entryFile(dir, account.id).writeBytes(byteArrayOf(9, 9, 9))
            assertThat(NavidromePerAccountStorage(dir, cipher).load().corruptAccounts)
                .hasSize(1)

            val healed = account.copy(
                credentials = account.credentials.copy(password = "new-secret")
            )
            NavidromePerAccountStorage(dir, cipher).writeAccount(healed)

            val loaded = NavidromePerAccountStorage(dir, cipher).load()
            assertThat(loaded.accounts).containsExactly(healed)
            assertThat(loaded.corruptAccounts).isEmpty()
        }
    }
}
