package com.crosswalkdata.di.trans.steps.datamasking;

import org.pentaho.di.core.injection.Injection;

/**
 * One masking rule: which field, which method, the method's options and where the result goes.
 *
 * <p>Options by method: {@code partial} uses keep first / keep last / mask character (defaults 0, 4, *);
 * {@code email} uses mask character and setting = keep domain Y/N (default Y); {@code hash} uses setting = output
 * length (default 64); {@code redact} uses setting = replacement text (default ****); {@code generalize_date} uses
 * setting = YEAR, MONTH or DAY (default YEAR); {@code bucket_number} uses setting = bucket size (required).</p>
 */
public class MaskingRule implements Cloneable {

  @Injection( name = "FIELD", group = "RULES" )
  private String field;

  @Injection( name = "METHOD", group = "RULES" )
  private String method;

  @Injection( name = "KEEP_FIRST", group = "RULES" )
  private String keepFirst;

  @Injection( name = "KEEP_LAST", group = "RULES" )
  private String keepLast;

  @Injection( name = "MASK_CHARACTER", group = "RULES" )
  private String maskCharacter;

  @Injection( name = "SETTING", group = "RULES" )
  private String setting;

  /** Blank replaces the field in place. */
  @Injection( name = "OUTPUT_FIELD", group = "RULES" )
  private String outputField;

  public MaskingRule() {
  }

  public MaskingRule( String field, String method ) {
    this.field = field;
    this.method = method;
  }

  public MaskingMethod getMaskingMethod() {
    return MaskingMethod.fromCode( method );
  }

  public String getField() {
    return field;
  }

  public void setField( String field ) {
    this.field = field;
  }

  public String getMethod() {
    return method;
  }

  public void setMethod( String method ) {
    this.method = method;
  }

  public String getKeepFirst() {
    return keepFirst;
  }

  public void setKeepFirst( String keepFirst ) {
    this.keepFirst = keepFirst;
  }

  public String getKeepLast() {
    return keepLast;
  }

  public void setKeepLast( String keepLast ) {
    this.keepLast = keepLast;
  }

  public String getMaskCharacter() {
    return maskCharacter;
  }

  public void setMaskCharacter( String maskCharacter ) {
    this.maskCharacter = maskCharacter;
  }

  public String getSetting() {
    return setting;
  }

  public void setSetting( String setting ) {
    this.setting = setting;
  }

  public String getOutputField() {
    return outputField;
  }

  public void setOutputField( String outputField ) {
    this.outputField = outputField;
  }

  @Override
  public MaskingRule clone() {
    try {
      return (MaskingRule) super.clone();
    } catch ( CloneNotSupportedException e ) {
      throw new IllegalStateException( e );
    }
  }
}
