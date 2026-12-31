// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.skills

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillInstallerTest {

    @Test
    fun `parses github repo and tree urls`() {
        assertEquals(
            SkillInstaller.GithubRef("openai", "skills", null, null),
            SkillInstaller.parseGithubRef("openai/skills"),
        )
        assertEquals(
            SkillInstaller.GithubRef("openai", "skills", null, null),
            SkillInstaller.parseGithubRef("https://github.com/openai/skills.git"),
        )
        assertEquals(
            SkillInstaller.GithubRef("openai", "skills", "main", "skills/pdf"),
            SkillInstaller.parseGithubRef("https://github.com/openai/skills/tree/main/skills/pdf"),
        )
        assertEquals(
            SkillInstaller.GithubRef("acme", "agent-skills", "dev", "skills/.experimental/foo"),
            SkillInstaller.parseGithubRef("acme/agent-skills/tree/dev/skills/.experimental/foo"),
        )
        assertNull(SkillInstaller.parseGithubRef("not a url"))
        assertNull(SkillInstaller.parseGithubRef("https://example.com/foo/bar"))
    }

    @Test
    fun `skill name comes from frontmatter or fallback`() {
        val md = "---\nname: pdf-tools\ndescription: Work with PDFs\n---\n\n# Body\n"
        assertEquals("pdf-tools", SkillInstaller.parseSkillName(md, "fallback"))
        assertEquals("My Skill", SkillInstaller.parseSkillName("# no frontmatter", "My Skill"))
        assertEquals("fallback", SkillInstaller.parseSkillName("---\ndescription: no name\n---\n", "fallback"))
        assertEquals("foo-bar", SkillInstaller.sanitizeName(" Foo  Bar! "))
    }

    @Test
    fun `parses skill description from frontmatter`() {
        assertEquals("Work with PDFs", SkillInstaller.parseSkillDescription("---\nname: pdf\ndescription: Work with PDFs\n---\n"))
        assertEquals("Quoted desc", SkillInstaller.parseSkillDescription("---\nname: x\ndescription: \"Quoted desc\"\n---\n"))
        assertEquals("", SkillInstaller.parseSkillDescription("# no frontmatter"))
    }

    @Test
    fun `scans installed skills from rootfs skill directories`() {
        val root = Files.createTempDirectory("rootfs-scan").toFile()
        try {
            val codex = File(root, "root/.codex/skills/local-one").apply { mkdirs() }
            File(codex, "SKILL.md").writeText("---\nname: local-one\ndescription: Local skill\n---\n")
            val agents = File(root, "root/.agents/skills/agents-two").apply { mkdirs() }
            File(agents, "SKILL.md").writeText("---\nname: agents-two\ndescription: From agents dir\n---\n")
            File(root, "root/.codex/skills/not-a-skill").mkdirs()
            val list = SkillInstaller.scanInstalled(root)
            assertEquals(listOf("agents-two", "local-one"), list.map { it.name }.sorted())
            assertEquals("Local skill", list.first { it.name == "local-one" }.description)
            assertEquals("user", list.first { it.name == "local-one" }.scope)
            assertTrue(list.all { it.path.isNotBlank() })
        } finally {
            root.deleteRecursively()
        }
    }

    private fun zipBytes(entries: Map<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, body) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(body.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun `installs every skill folder found in the archive`() {
        val root = Files.createTempDirectory("skills-root").toFile()
        try {
            val zip = zipBytes(
                mapOf(
                    "repo-main/README.md" to "readme",
                    "repo-main/skills/foo/SKILL.md" to "---\nname: foo-skill\ndescription: Foo\n---\nbody",
                    "repo-main/skills/foo/scripts/run.sh" to "echo hi",
                    "repo-main/skills/bar/SKILL.md" to "---\nname: bar\ndescription: Bar\n---\nbody",
                ),
            )
            val installed = SkillInstaller.installZip(
                ByteArrayInputStream(zip),
                root,
                SkillInstaller.GithubRef("owner", "repo", "main", null),
            )
            assertEquals(setOf("foo-skill", "bar"), installed.toSet())
            assertTrue(File(root, "foo-skill/SKILL.md").isFile)
            assertEquals("echo hi", File(root, "foo-skill/scripts/run.sh").readText())
            assertTrue(File(root, "bar/SKILL.md").isFile)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `installs a single skill folder when a tree path is given`() {
        val root = Files.createTempDirectory("skills-root2").toFile()
        try {
            val zip = zipBytes(
                mapOf(
                    "repo-main/skills/foo/SKILL.md" to "---\nname: foo-skill\ndescription: Foo\n---\n",
                    "repo-main/skills/bar/SKILL.md" to "---\nname: bar\ndescription: Bar\n---\n",
                    "repo-main/skills/foo/references/a.md" to "ref",
                ),
            )
            val installed = SkillInstaller.installZip(
                ByteArrayInputStream(zip),
                root,
                SkillInstaller.GithubRef("owner", "repo", "main", "skills/foo"),
            )
            assertEquals(listOf("foo-skill"), installed)
            assertTrue(File(root, "foo-skill/SKILL.md").isFile)
            assertEquals("ref", File(root, "foo-skill/references/a.md").readText())
            assertTrue(!File(root, "bar").exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
