package com.crosswalkdata.di.trans.steps.datamasking;

import org.pentaho.di.core.Const;
import org.pentaho.di.core.encryption.Encr;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.exception.KettleValueException;
import org.pentaho.di.core.row.RowDataUtil;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.i18n.BaseMessages;
import org.pentaho.di.trans.Trans;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStep;
import org.pentaho.di.trans.step.StepDataInterface;
import org.pentaho.di.trans.step.StepInterface;
import org.pentaho.di.trans.step.StepMeta;
import org.pentaho.di.trans.step.StepMetaInterface;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Masks the configured fields of every row. */
public class DataMasking extends BaseStep implements StepInterface {

  /** The license allowance for this execution (CWDI-162). */
  private PreviewCap previewCap = PreviewCap.NONE;

  private static final Class<?> PKG = DataMaskingMeta.class;

  private DataMaskingMeta meta;
  private DataMaskingData data;

  public DataMasking( StepMeta stepMeta, StepDataInterface stepDataInterface, int copyNr, TransMeta transMeta,
                      Trans trans ) {
    super( stepMeta, stepDataInterface, copyNr, transMeta, trans );
  }

  /** One prepared rule: options parsed once, applied to every row. */
  interface Masker {
    Object mask( Object value ) throws KettleValueException;
  }

  @Override
  public boolean init( StepMetaInterface smi, StepDataInterface sdi ) {
    meta = (DataMaskingMeta) smi;
    data = (DataMaskingData) sdi;
    // License gate first: no connection, request or other side effect happens before it allows the run.
    try {
      previewCap = PreviewCap.start( this );
    } catch ( org.pentaho.di.core.exception.KettleException denied ) {
      logError( denied.getMessage() );
      setErrors( 1 );
      return false;
    }
    if ( !super.init( smi, sdi ) ) {
      return false;
    }
    if ( meta.needsKey() ) {
      String key = Encr.decryptPasswordOptionallyEncrypted( environmentSubstitute( meta.getSecretKey() ) );
      if ( Const.isEmpty( key ) ) {
        logError( BaseMessages.getString( PKG, "DataMasking.Error.NoKey" ) );
        return false;
      }
      data.key = key.getBytes( StandardCharsets.UTF_8 );
    }
    return true;
  }

  @Override
  public boolean processRow( StepMetaInterface smi, StepDataInterface sdi ) throws KettleException {
    Object[] row = getRow();
    if ( row == null ) {
      setOutputDone();
      return false;
    }
    if ( first ) {
      first = false;
      data.outputRowMeta = getInputRowMeta().clone();
      List<DataMaskingMeta.ResolvedRule> resolved = meta.resolve( data.outputRowMeta, getStepname(), this );
      data.rules = resolved.toArray( new DataMaskingMeta.ResolvedRule[ 0 ] );
      List<Masker> maskers = new ArrayList<>();
      for ( DataMaskingMeta.ResolvedRule rule : resolved ) {
        maskers.add( prepare( rule ) );
      }
      data.maskers = maskers.toArray( new Masker[ 0 ] );
    }
    Object[] out = RowDataUtil.resizeArray( row, data.outputRowMeta.size() );
    for ( int i = 0; i < data.rules.length; i++ ) {
      DataMaskingMeta.ResolvedRule rule = data.rules[ i ];
      Object value = out[ rule.sourceIndex ];
      out[ rule.targetIndex ] = value == null || rule.source.isNull( value ) ? null : data.maskers[ i ].mask( value );
    }
    putRow( data.outputRowMeta, out );
    return true;
  }

  private Masker prepare( DataMaskingMeta.ResolvedRule resolved ) throws KettleException {
    MaskingRule rule = resolved.rule;
    ValueMetaInterface source = resolved.source;
    String field = source.getName();
    String setting = environmentSubstitute( rule.getSetting() );
    switch ( resolved.method ) {
      case PARTIAL: {
        int first = number( rule.getKeepFirst(), 0, field, "keep first" );
        int last = number( rule.getKeepLast(), 4, field, "keep last" );
        char mask = maskChar( rule );
        return v -> Maskers.partial( source.getString( v ), first, last, mask );
      }
      case EMAIL: {
        boolean keepDomain = Const.isEmpty( setting ) || "Y".equalsIgnoreCase( setting.trim() );
        char mask = maskChar( rule );
        return v -> Maskers.email( source.getString( v ), keepDomain, mask );
      }
      case HASH: {
        int length = number( setting, 0, field, "hash length" );
        byte[] key = data.key;
        return v -> Maskers.hash( source.getString( v ), key, length );
      }
      case PSEUDONYM: {
        byte[] key = data.key;
        return v -> Maskers.pseudonym( source.getString( v ), key );
      }
      case REDACT: {
        String replacement = rule.getSetting() == null ? "****" : setting;
        return v -> replacement;
      }
      case NULLIFY:
        return v -> null;
      case GENERALIZE_DATE: {
        String level = Const.isEmpty( setting ) ? "YEAR" : setting;
        if ( !"YEAR".equals( Maskers.normalise( level ) ) && !"MONTH".equals( Maskers.normalise( level ) )
          && !"DAY".equals( Maskers.normalise( level ) ) ) {
          throw new KettleException( BaseMessages.getString( PKG, "DataMasking.Error.DateLevel", field, level ) );
        }
        ZoneId zone = ZoneId.systemDefault();
        return v -> Maskers.generalizeDate( source.getDate( v ), level, zone );
      }
      case BUCKET_NUMBER: {
        if ( Const.isEmpty( setting ) ) {
          throw new KettleException( BaseMessages.getString( PKG, "DataMasking.Error.BucketSize", field ) );
        }
        BigDecimal size;
        try {
          size = new BigDecimal( setting.trim() );
        } catch ( NumberFormatException e ) {
          throw new KettleException( BaseMessages.getString( PKG, "DataMasking.Error.BucketSize", field ) );
        }
        if ( size.signum() <= 0 ) {
          throw new KettleException( BaseMessages.getString( PKG, "DataMasking.Error.BucketSize", field ) );
        }
        return v -> {
          BigDecimal bucket = Maskers.bucket( source.getBigNumber( v ), size );
          switch ( source.getType() ) {
            case ValueMetaInterface.TYPE_INTEGER:
              return bucket.longValue();
            case ValueMetaInterface.TYPE_NUMBER:
              return bucket.doubleValue();
            default:
              return bucket;
          }
        };
      }
      default:
        throw new KettleException( "Unsupported masking method " + resolved.method );
    }
  }

  private char maskChar( MaskingRule rule ) {
    String c = environmentSubstitute( rule.getMaskCharacter() );
    return Const.isEmpty( c ) ? '*' : c.charAt( 0 );
  }

  private int number( String text, int fallback, String field, String option ) throws KettleException {
    String value = environmentSubstitute( text );
    if ( Const.isEmpty( value ) ) {
      return fallback;
    }
    try {
      int n = Integer.parseInt( value.trim() );
      if ( n < 0 ) {
        throw new NumberFormatException();
      }
      return n;
    } catch ( NumberFormatException e ) {
      throw new KettleException( BaseMessages.getString( PKG, "DataMasking.Error.Option", option, field, value ) );
    }
  }

  /** Not-licensed preview (CWDI-162): at most PluginLicense.PREVIEW_ROWS rows leave this step. */
  @Override
  public void putRow( org.pentaho.di.core.row.RowMetaInterface rowMeta, Object[] row )
    throws org.pentaho.di.core.exception.KettleStepException {
    if ( previewCap.admit() ) {
      super.putRow( rowMeta, row );
    }
  }
}
