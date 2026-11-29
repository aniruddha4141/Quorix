package com.quorix.passwordmanager;

import com.quorix.passwordmanager.security.PasswordGeneratorService;
import com.quorix.passwordmanager.security.PasswordGeneratorService.Options;
import com.quorix.passwordmanager.security.PasswordStrengthAnalyzer;
import com.quorix.passwordmanager.security.PasswordStrengthAnalyzer.StrengthTier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordGeneratorAndStrengthTest {

    private final PasswordGeneratorService generator = new PasswordGeneratorService();

    @Test
    void generatesExactLengthAndRespectsAmbiguousExclusion() {
        Options opts = new Options(24, true, true, true, true, true);
        for (int i = 0; i < 20; i++) {
            String pw = generator.generate(opts);
            assertEquals(24, pw.length());
            assertFalse(pw.matches(".*[0OIl1].*"), "Ambiguous characters must be excluded: " + pw);
            assertTrue(pw.chars().anyMatch(Character::isUpperCase));
            assertTrue(pw.chars().anyMatch(Character::isLowerCase));
            assertTrue(pw.chars().anyMatch(Character::isDigit));
        }
    }

    @Test
    void throwsWhenNoCharacterSetsEnabled() {
        Options invalid = new Options(16, false, false, false, false, true);
        assertThrows(IllegalArgumentException.class, () -> generator.generate(invalid));
    }

    @Test
    void strengthAnalyzerDetectsWeakVsStrongPasswords() {
        PasswordStrengthAnalyzer.Assessment weak1 = PasswordStrengthAnalyzer.analyze("password123");
        assertTrue(weak1.isWeak());
        assertEquals(StrengthTier.WEAK, weak1.tier());

        PasswordStrengthAnalyzer.Assessment weak2 = PasswordStrengthAnalyzer.analyze("abc12");
        assertTrue(weak2.isWeak());

        PasswordStrengthAnalyzer.Assessment strong = PasswordStrengthAnalyzer.analyze("v9$Kx!2mP#qL8zR4tW7@");
        assertFalse(strong.isWeak());
        assertEquals(StrengthTier.STRONG, strong.tier());
        assertTrue(strong.entropyBits() > 90);
    }
}
