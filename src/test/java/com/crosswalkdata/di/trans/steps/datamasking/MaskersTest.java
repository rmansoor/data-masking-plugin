package com.crosswalkdata.di.trans.steps.datamasking;

import org.junit.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Date;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MaskersTest {

  private static final byte[] KEY = "test-secret".getBytes( StandardCharsets.UTF_8 );

  @Test
  public void partialKeepsSeparatorsAndTheRequestedEnds() {
    assertEquals( "****-****-****-1234", Maskers.partial( "4111-1111-1111-1234", 0, 4, '*' ) );
    assertEquals( "41**-****-****-1234", Maskers.partial( "4111-1111-1111-1234", 2, 4, '*' ) );
    assertEquals( "(***) ***-4567", Maskers.partial( "(555) 123-4567", 0, 4, '*' ) );
    assertEquals( "Z##", Maskers.partial( "Zoë", 1, 0, '#' ) );
  }

  @Test
  public void partialNeverRevealsShortValues() {
    assertEquals( "short values are masked completely, not revealed", "***",
      Maskers.partial( "123", 0, 4, '*' ) );
    assertNull( Maskers.partial( null, 0, 4, '*' ) );
  }

  @Test
  public void emailKeepsFirstCharacterAndDomain() {
    assertEquals( "j*******@example.com", Maskers.email( "j.smith1@example.com", true, '*' ) );
    assertEquals( "j*******@*******.***", Maskers.email( "j.smith1@example.com", false, '*' ) );
    assertEquals( "not an address: partial masking, separators kept", "n**-*******", Maskers.email( "not-address", true, '*' ) );
  }

  @Test
  public void hashIsKeyedDeterministicAndTruncatable() {
    String a = Maskers.hash( "customer42@example.com", KEY, 0 );
    assertEquals( 64, a.length() );
    assertEquals( "same input and key give the same hash (joinable)", a,
      Maskers.hash( "customer42@example.com", KEY, 0 ) );
    assertNotEquals( "a different key gives a different hash", a,
      Maskers.hash( "customer42@example.com", "other".getBytes( StandardCharsets.UTF_8 ), 0 ) );
    assertEquals( a.substring( 0, 16 ), Maskers.hash( "customer42@example.com", KEY, 16 ) );
    // Known answer: HMAC-SHA256(key="key", "The quick brown fox jumps over the lazy dog")
    assertEquals( "f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8",
      Maskers.hash( "The quick brown fox jumps over the lazy dog", "key".getBytes( StandardCharsets.UTF_8 ), 0 ) );
  }

  @Test
  public void pseudonymKeepsTheFormatAndIsDeterministic() {
    String p = Maskers.pseudonym( "AB-1234-xy z9", KEY );
    assertTrue( p, p.matches( "[A-Z]{2}-[0-9]{4}-[a-z]{2} [a-z][0-9]" ) );
    assertEquals( p, Maskers.pseudonym( "AB-1234-xy z9", KEY ) );
    assertNotEquals( p, Maskers.pseudonym( "AB-1234-xy z8", KEY ) );
    String longValue = "1234567890".repeat( 10 );
    assertTrue( "long values use an extended key stream", Maskers.pseudonym( longValue, KEY ).matches( "[0-9]{100}" ) );
  }

  @Test
  public void generalizeDateTruncatesInTheGivenZone() {
    ZoneId berlin = ZoneId.of( "Europe/Berlin" );
    Date birth = Date.from( Instant.parse( "1984-07-23T10:15:00Z" ) );
    assertEquals( Date.from( Instant.parse( "1983-12-31T23:00:00Z" ) ), Maskers.generalizeDate( birth, "year", berlin ) );
    assertEquals( Date.from( Instant.parse( "1984-06-30T22:00:00Z" ) ), Maskers.generalizeDate( birth, "MONTH", berlin ) );
    assertTrue( Maskers.generalizeDate( java.sql.Timestamp.from( birth.toInstant() ), "DAY", berlin )
      instanceof java.sql.Timestamp );
  }

  @Test
  public void bucketRoundsDownToAMultiple() {
    assertEquals( new BigDecimal( "35" ), Maskers.bucket( new BigDecimal( "37" ), new BigDecimal( "5" ) ) );
    assertEquals( new BigDecimal( "-5" ), Maskers.bucket( new BigDecimal( "-3" ), new BigDecimal( "5" ) ) );
    assertEquals( new BigDecimal( "52000" ), Maskers.bucket( new BigDecimal( "52999.99" ), new BigDecimal( "1000" ) ) );
  }

  @Test
  public void methodCodesRoundTrip() {
    for ( MaskingMethod m : MaskingMethod.values() ) {
      assertEquals( m, MaskingMethod.fromCode( m.getCode() ) );
    }
    assertEquals( MaskingMethod.GENERALIZE_DATE, MaskingMethod.fromCode( "GENERALIZE_DATE" ) );
    assertNull( MaskingMethod.fromCode( "encrypt" ) );
  }
}
