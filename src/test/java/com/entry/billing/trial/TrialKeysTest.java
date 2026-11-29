package com.entry.billing.trial;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TrialKeysTest {

    private static final String BEOGRADSKA_12 = AddressKey.of("Beogradska", "12", "", "Beograd");

    @Test
    void sameAddressInDifferentSpellings() {
        assertThat(BEOGRADSKA_12).isEqualTo("beograd|beogradska|12|1");
        assertThat(AddressKey.of("ul. Beogradska", "br. 12", "Ulaz 1", "BEOGRAD")).isEqualTo(BEOGRADSKA_12);
        assertThat(AddressKey.of("Beogradska ulica", " 12 ", "01", " Beograd ")).isEqualTo(BEOGRADSKA_12);
        assertThat(AddressKey.of("Улица Београдска", "12", null, "Београд")).isEqualTo(BEOGRADSKA_12);
    }

    @Test
    void serbianLettersAndBoulevards() {
        String key = AddressKey.of("Bulevar oslobođenja", "12A", "2", "Novi Sad");
        assertThat(key).isEqualTo("novi sad|bulevar oslobodjenja|12a|2");
        assertThat(AddressKey.of("bul. Oslobodjenja", "12 a", "ulaz 2", "Novi  Sad")).isEqualTo(key);
        assertThat(AddressKey.of("Булевар ослобођења", "12-а", "2", "Нови Сад")).isEqualTo(key);
        assertThat(AddressKey.of("Žička", "3", "", "Čačak")).isEqualTo("cacak|zicka|3|1");
    }

    @Test
    void differentEntrancesOrBuildingsDiffer() {
        assertThat(AddressKey.of("Beogradska", "12", "2", "Beograd")).isNotEqualTo(BEOGRADSKA_12);
        assertThat(AddressKey.of("Beogradska", "12a", "", "Beograd")).isNotEqualTo(BEOGRADSKA_12);
        assertThat(AddressKey.of("Beogradska", "12", "", "Novi Sad")).isNotEqualTo(BEOGRADSKA_12);
    }

    @Test
    void emailAliasesOfOneMailbox() {
        assertThat(PersonKey.of("  Ana.Petrovic+entry@Gmail.com")).isEqualTo("anapetrovic@gmail.com");
        assertThat(PersonKey.of("a.n.a.petrovic@googlemail.com")).isEqualTo("anapetrovic@gmail.com");
        assertThat(PersonKey.of("ana.petrovic+2@outlook.com")).isEqualTo("ana.petrovic@outlook.com");
        assertThat(PersonKey.of("ana.petrovic@outlook.com")).isNotEqualTo("anapetrovic@outlook.com");
    }
}
