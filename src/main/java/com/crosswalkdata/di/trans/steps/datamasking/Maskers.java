package com.crosswalkdata.di.trans.steps.datamasking;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.Locale;

/**
 * The masking functions. Pure and deterministic: the same input, options and key always give the same output, so
 * masked identifiers stay joinable across tables and runs. Null in, null out.
 */
public final class Maskers {

  private static final String HMAC = "HmacSHA256";

  private Maskers() {
  }

  /**
   * Keeps the first {@code keepStart} and last {@code keepEnd} letters/digits and replaces the others with
   * {@code maskChar}. Other characters (spaces, - . @ / and so on) are kept, so formats stay recognisable. A value
   * with no more letters/digits than would be kept is masked completely rather than revealed.
   */
  public static String partial( String value, int keepStart, int keepEnd, char maskChar ) {
    if ( value == null ) {
      return null;
    }
    int alnum = 0;
    for ( int i = 0; i < value.length(); i++ ) {
      alnum += Character.isLetterOrDigit( value.charAt( i ) ) ? 1 : 0;
    }
    boolean revealNothing = alnum <= Math.max( 0, keepStart ) + Math.max( 0, keepEnd );
    StringBuilder out = new StringBuilder( value.length() );
    int seen = 0;
    for ( int i = 0; i < value.length(); i++ ) {
      char c = value.charAt( i );
      if ( !Character.isLetterOrDigit( c ) ) {
        out.append( c );
        continue;
      }
      boolean keep = !revealNothing && ( seen < keepStart || seen >= alnum - keepEnd );
      out.append( keep ? c : maskChar );
      seen++;
    }
    return out.toString();
  }

  /**
   * Masks the part of an e-mail address before the @ except its first character; the domain is kept when
   * {@code keepDomain} is true. Values without an @ are masked as {@link #partial} keeping the first character.
   */
  public static String email( String value, boolean keepDomain, char maskChar ) {
    if ( value == null ) {
      return null;
    }
    int at = value.lastIndexOf( '@' );
    if ( at <= 0 ) {
      return partial( value, 1, 0, maskChar );
    }
    String local = value.substring( 0, at );
    String domain = value.substring( at + 1 );
    StringBuilder out = new StringBuilder( value.length() );
    out.append( local.charAt( 0 ) );
    for ( int i = 1; i < local.length(); i++ ) {
      out.append( maskChar );
    }
    out.append( '@' ).append( keepDomain ? domain : partial( domain, 0, 0, maskChar ) );
    return out.toString();
  }

  /** HMAC-SHA256 of the value as lowercase hex, optionally truncated to {@code length} characters (0 = all 64). */
  public static String hash( String value, byte[] key, int length ) {
    if ( value == null ) {
      return null;
    }
    byte[] digest = hmac( key, value.getBytes( StandardCharsets.UTF_8 ) );
    StringBuilder hex = new StringBuilder( 64 );
    for ( byte b : digest ) {
      hex.append( Character.forDigit( ( b >> 4 ) & 0xF, 16 ) ).append( Character.forDigit( b & 0xF, 16 ) );
    }
    return length > 0 && length < hex.length() ? hex.substring( 0, length ) : hex.toString();
  }

  /**
   * A one-way, deterministic pseudonym with the same shape as the input: each digit becomes a digit, each lowercase
   * letter a lowercase letter, each uppercase letter an uppercase letter; everything else is kept. Derived from a
   * keyed hash of the whole value, so equal inputs map to equal pseudonyms. Not reversible; different inputs can
   * rarely map to the same pseudonym.
   */
  public static String pseudonym( String value, byte[] key ) {
    if ( value == null ) {
      return null;
    }
    byte[] seed = hmac( key, value.getBytes( StandardCharsets.UTF_8 ) );
    StringBuilder out = new StringBuilder( value.length() );
    byte[] block = seed;
    int counter = 0;
    int used = 0;
    for ( int i = 0; i < value.length(); i++ ) {
      char c = value.charAt( i );
      if ( !isAsciiAlnum( c ) ) {
        out.append( c );
        continue;
      }
      if ( used == block.length ) {
        // Extend the key stream for long values: HMAC(key, seed || counter).
        counter++;
        byte[] next = new byte[ seed.length + 4 ];
        System.arraycopy( seed, 0, next, 0, seed.length );
        next[ seed.length ] = (byte) ( counter >>> 24 );
        next[ seed.length + 1 ] = (byte) ( counter >>> 16 );
        next[ seed.length + 2 ] = (byte) ( counter >>> 8 );
        next[ seed.length + 3 ] = (byte) counter;
        block = hmac( key, next );
        used = 0;
      }
      int r = block[ used++ ] & 0xFF;
      if ( c >= '0' && c <= '9' ) {
        out.append( (char) ( '0' + r % 10 ) );
      } else if ( c >= 'a' && c <= 'z' ) {
        out.append( (char) ( 'a' + r % 26 ) );
      } else {
        out.append( (char) ( 'A' + r % 26 ) );
      }
    }
    return out.toString();
  }

  /** Truncates a date to the start of its year, month or day in the given time zone. */
  public static Date generalizeDate( Date value, String level, ZoneId zone ) {
    if ( value == null ) {
      return null;
    }
    LocalDate day = value.toInstant().atZone( zone ).toLocalDate();
    switch ( normalise( level ) ) {
      case "YEAR":
        day = day.withDayOfYear( 1 );
        break;
      case "MONTH":
        day = day.withDayOfMonth( 1 );
        break;
      case "DAY":
        break;
      default:
        throw new IllegalArgumentException( "Date generalization level must be YEAR, MONTH or DAY, not '" + level
          + "'" );
    }
    Instant start = day.atStartOfDay( zone ).toInstant();
    return value instanceof java.sql.Timestamp ? java.sql.Timestamp.from( start ) : Date.from( start );
  }

  /** Rounds down to a multiple of {@code size}: 37 with size 5 gives 35; -3 with size 5 gives -5. */
  public static BigDecimal bucket( BigDecimal value, BigDecimal size ) {
    if ( value == null ) {
      return null;
    }
    if ( size.signum() <= 0 ) {
      throw new IllegalArgumentException( "The bucket size must be greater than zero" );
    }
    return value.divide( size, 0, RoundingMode.FLOOR ).multiply( size );
  }

  static String normalise( String text ) {
    return text == null ? "" : text.trim().toUpperCase( Locale.ROOT );
  }

  private static boolean isAsciiAlnum( char c ) {
    return ( c >= '0' && c <= '9' ) || ( c >= 'a' && c <= 'z' ) || ( c >= 'A' && c <= 'Z' );
  }

  private static byte[] hmac( byte[] key, byte[] data ) {
    try {
      Mac mac = Mac.getInstance( HMAC );
      mac.init( new SecretKeySpec( key, HMAC ) );
      return mac.doFinal( data );
    } catch ( GeneralSecurityException e ) {
      throw new IllegalStateException( "HMAC-SHA256 is not available in this JVM", e );
    }
  }
}
