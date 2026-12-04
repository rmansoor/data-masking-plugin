package com.crosswalkdata.di.trans.steps.datamasking;

import java.util.Locale;

/** The masking methods a rule can apply. The code is what is stored in transformations; never rename it. */
public enum MaskingMethod {
  /** Keep the first/last N letters and digits, mask the rest; separators such as - . @ and spaces are kept. */
  PARTIAL( "partial", true ),
  /** j.smith@example.com -> j*******@example.com */
  EMAIL( "email", true ),
  /** Keyed SHA-256 (HMAC) as hex: one-way and deterministic, so masked keys still join across data sets. */
  HASH( "hash", true ),
  /** One-way, deterministic replacement that keeps the format: digits stay digits, letters stay letters. */
  PSEUDONYM( "pseudonym", true ),
  /** Replace every value with fixed text. */
  REDACT( "redact", true ),
  /** Replace every value with null. Keeps the field's type. */
  NULLIFY( "nullify", false ),
  /** Truncate a date to its year, month or day. Keeps the Date/Timestamp type. */
  GENERALIZE_DATE( "generalize_date", false ),
  /** Round a number down to a multiple (ages into 5-year bands, salaries into 1000s). Keeps the numeric type. */
  BUCKET_NUMBER( "bucket_number", false );

  private final String code;
  private final boolean producesText;

  MaskingMethod( String code, boolean producesText ) {
    this.code = code;
    this.producesText = producesText;
  }

  public String getCode() {
    return code;
  }

  /** True when the masked value is always a String, whatever the input type. */
  public boolean producesText() {
    return producesText;
  }

  /** True when the method needs the step's secret key. */
  public boolean needsKey() {
    return this == HASH || this == PSEUDONYM;
  }

  public static MaskingMethod fromCode( String code ) {
    if ( code == null ) {
      return null;
    }
    String wanted = code.trim().toLowerCase( Locale.ROOT );
    for ( MaskingMethod method : values() ) {
      if ( method.code.equals( wanted ) || method.name().equalsIgnoreCase( wanted ) ) {
        return method;
      }
    }
    return null;
  }

  public static String[] codes() {
    String[] codes = new String[ values().length ];
    for ( int i = 0; i < codes.length; i++ ) {
      codes[ i ] = values()[ i ].code;
    }
    return codes;
  }
}
