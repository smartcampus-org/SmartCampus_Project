package com.smartcampus.smartcampus;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Démarrage complet du contexte Spring sur H2 (profil « test »).
 * Sprint 5 : sans le profil, le test cherchait MySQL sur localhost et échouait.
 * Le démarrage sur un vrai MySQL est couvert par {@code MySqlContainerIT}.
 */
@SpringBootTest
@ActiveProfiles("test")
class SmartcampusApplicationTests {

	@Test
	void contextLoads() {
	}

}
