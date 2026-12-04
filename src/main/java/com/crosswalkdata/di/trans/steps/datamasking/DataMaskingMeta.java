package com.crosswalkdata.di.trans.steps.datamasking;

import org.pentaho.di.core.CheckResult;
import org.pentaho.di.core.CheckResultInterface;
import org.pentaho.di.core.Const;
import org.pentaho.di.core.annotations.Step;
import org.pentaho.di.core.database.DatabaseMeta;
import org.pentaho.di.core.encryption.Encr;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.exception.KettleStepException;
import org.pentaho.di.core.exception.KettleXMLException;
import org.pentaho.di.core.injection.Injection;
import org.pentaho.di.core.injection.InjectionDeep;
import org.pentaho.di.core.injection.InjectionSupported;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaString;
import org.pentaho.di.core.variables.VariableSpace;
import org.pentaho.di.core.xml.XMLHandler;
import org.pentaho.di.i18n.BaseMessages;
import org.pentaho.di.repository.ObjectId;
import org.pentaho.di.repository.Repository;
import org.pentaho.di.trans.Trans;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStepMeta;
import org.pentaho.di.trans.step.StepDataInterface;
import org.pentaho.di.trans.step.StepInterface;
import org.pentaho.di.trans.step.StepMeta;
import org.pentaho.di.trans.step.StepMetaInterface;
import org.pentaho.metastore.api.IMetaStore;
import org.w3c.dom.Node;

import java.util.ArrayList;
import java.util.List;

/** Settings of the "Data Masking" step. */
@Step(
  id = "DataMasking",
  name = "DataMasking.Name",
  description = "DataMasking.Description",
  image = "com/crosswalkdata/di/trans/steps/datamasking/data-masking.svg",
  categoryDescription = "i18n:org.pentaho.di.trans.step:BaseStep.Category.Transform",
  i18nPackageName = "com.crosswalkdata.di.trans.steps.datamasking",
  documentationUrl = "DataMasking.DocumentationURL" )
@InjectionSupported( localizationPrefix = "DataMasking.Injection.", groups = { "RULES" } )
public class DataMaskingMeta extends BaseStepMeta implements StepMetaInterface {

  private static final Class<?> PKG = DataMaskingMeta.class;

  /** Secret for the hash and pseudonym methods. Stored encrypted (PDI's password encoding) unless it is a variable. */
  @Injection( name = "SECRET_KEY" )
  private String secretKey;

  @InjectionDeep
  private MaskingRule[] rules = new MaskingRule[ 0 ];

  @Override
  public void setDefault() {
    secretKey = null;
    rules = new MaskingRule[ 0 ];
  }

  @Override
  public Object clone() {
    DataMaskingMeta copy = (DataMaskingMeta) super.clone();
    copy.rules = new MaskingRule[ rules.length ];
    for ( int i = 0; i < rules.length; i++ ) {
      copy.rules[ i ] = rules[ i ].clone();
    }
    return copy;
  }

  /** A rule resolved against a row layout: where it reads, where it writes and the masked value's metadata. */
  public static final class ResolvedRule {
    public final MaskingRule rule;
    public final MaskingMethod method;
    public final int sourceIndex;
    public final ValueMetaInterface source;
    public final int targetIndex;
    public final ValueMetaInterface target;

    ResolvedRule( MaskingRule rule, MaskingMethod method, int sourceIndex, ValueMetaInterface source,
                  int targetIndex, ValueMetaInterface target ) {
      this.rule = rule;
      this.method = method;
      this.sourceIndex = sourceIndex;
      this.source = source;
      this.targetIndex = targetIndex;
      this.target = target;
    }
  }

  /**
   * Applies the rules, in order, to {@code row} (which becomes the output layout) and returns where each reads and
   * writes. A rule may mask a field produced by an earlier rule.
   */
  public List<ResolvedRule> resolve( RowMetaInterface row, String origin, VariableSpace space )
    throws KettleStepException {
    List<ResolvedRule> resolved = new ArrayList<>();
    for ( MaskingRule rule : rules ) {
      String fieldName = space.environmentSubstitute( rule.getField() );
      MaskingMethod method = rule.getMaskingMethod();
      if ( method == null ) {
        throw new KettleStepException( BaseMessages.getString( PKG, "DataMasking.Error.UnknownMethod",
          rule.getMethod(), fieldName ) );
      }
      int sourceIndex = row.indexOfValue( fieldName );
      if ( sourceIndex < 0 ) {
        throw new KettleStepException( BaseMessages.getString( PKG, "DataMasking.Error.FieldNotFound", fieldName ) );
      }
      ValueMetaInterface source = row.getValueMeta( sourceIndex );
      checkType( method, source );
      String output = space.environmentSubstitute( rule.getOutputField() );
      String targetName = Const.isEmpty( output ) ? source.getName() : output;
      ValueMetaInterface target;
      if ( method.producesText() ) {
        target = new ValueMetaString( targetName );
      } else {
        target = source.clone();
        target.setName( targetName );
      }
      target.setOrigin( origin );
      int targetIndex;
      if ( Const.isEmpty( output ) ) {
        row.setValueMeta( sourceIndex, target );
        targetIndex = sourceIndex;
      } else {
        row.addValueMeta( target );
        targetIndex = row.size() - 1;
      }
      resolved.add( new ResolvedRule( rule, method, sourceIndex, source, targetIndex, target ) );
    }
    return resolved;
  }

  private static void checkType( MaskingMethod method, ValueMetaInterface source ) throws KettleStepException {
    if ( method == MaskingMethod.GENERALIZE_DATE && !source.isDate() ) {
      throw new KettleStepException( BaseMessages.getString( PKG, "DataMasking.Error.NeedsDate", source.getName() ) );
    }
    if ( method == MaskingMethod.BUCKET_NUMBER && !source.isNumeric() ) {
      throw new KettleStepException( BaseMessages.getString( PKG, "DataMasking.Error.NeedsNumber",
        source.getName() ) );
    }
  }

  public boolean needsKey() {
    for ( MaskingRule rule : rules ) {
      MaskingMethod method = rule.getMaskingMethod();
      if ( method != null && method.needsKey() ) {
        return true;
      }
    }
    return false;
  }

  @Override
  public void getFields( RowMetaInterface row, String origin, RowMetaInterface[] info, StepMeta nextStep,
                         VariableSpace space, Repository repository, IMetaStore metaStore )
    throws KettleStepException {
    resolve( row, origin, space );
  }

  @Override
  public String getXML() {
    StringBuilder xml = new StringBuilder( 512 );
    xml.append( "    " ).append( XMLHandler.addTagValue( "secret_key",
      Encr.encryptPasswordIfNotUsingVariables( secretKey ) ) );
    xml.append( "    <rules>" ).append( Const.CR );
    for ( MaskingRule rule : rules ) {
      xml.append( "      <rule>" ).append( Const.CR );
      xml.append( "        " ).append( XMLHandler.addTagValue( "field", rule.getField() ) );
      xml.append( "        " ).append( XMLHandler.addTagValue( "method", rule.getMethod() ) );
      xml.append( "        " ).append( XMLHandler.addTagValue( "keep_first", rule.getKeepFirst() ) );
      xml.append( "        " ).append( XMLHandler.addTagValue( "keep_last", rule.getKeepLast() ) );
      xml.append( "        " ).append( XMLHandler.addTagValue( "mask_character", rule.getMaskCharacter() ) );
      xml.append( "        " ).append( XMLHandler.addTagValue( "setting", rule.getSetting() ) );
      xml.append( "        " ).append( XMLHandler.addTagValue( "output_field", rule.getOutputField() ) );
      xml.append( "      </rule>" ).append( Const.CR );
    }
    xml.append( "    </rules>" ).append( Const.CR );
    return xml.toString();
  }

  @Override
  public void loadXML( Node stepnode, List<DatabaseMeta> databases, IMetaStore metaStore )
    throws KettleXMLException {
    try {
      secretKey = Encr.decryptPasswordOptionallyEncrypted( XMLHandler.getTagValue( stepnode, "secret_key" ) );
      Node rulesNode = XMLHandler.getSubNode( stepnode, "rules" );
      int count = XMLHandler.countNodes( rulesNode, "rule" );
      rules = new MaskingRule[ count ];
      for ( int i = 0; i < count; i++ ) {
        Node node = XMLHandler.getSubNodeByNr( rulesNode, "rule", i );
        MaskingRule rule = new MaskingRule();
        rule.setField( XMLHandler.getTagValue( node, "field" ) );
        rule.setMethod( XMLHandler.getTagValue( node, "method" ) );
        rule.setKeepFirst( XMLHandler.getTagValue( node, "keep_first" ) );
        rule.setKeepLast( XMLHandler.getTagValue( node, "keep_last" ) );
        rule.setMaskCharacter( XMLHandler.getTagValue( node, "mask_character" ) );
        rule.setSetting( XMLHandler.getTagValue( node, "setting" ) );
        rule.setOutputField( XMLHandler.getTagValue( node, "output_field" ) );
        rules[ i ] = rule;
      }
    } catch ( Exception e ) {
      throw new KettleXMLException( "Unable to load the Data Masking step from XML", e );
    }
  }

  @Override
  public void saveRep( Repository rep, IMetaStore metaStore, ObjectId transformationId, ObjectId stepId )
    throws KettleException {
    rep.saveStepAttribute( transformationId, stepId, "secret_key",
      Encr.encryptPasswordIfNotUsingVariables( secretKey ) );
    for ( int i = 0; i < rules.length; i++ ) {
      MaskingRule rule = rules[ i ];
      rep.saveStepAttribute( transformationId, stepId, i, "rule_field", rule.getField() );
      rep.saveStepAttribute( transformationId, stepId, i, "rule_method", rule.getMethod() );
      rep.saveStepAttribute( transformationId, stepId, i, "rule_keep_first", rule.getKeepFirst() );
      rep.saveStepAttribute( transformationId, stepId, i, "rule_keep_last", rule.getKeepLast() );
      rep.saveStepAttribute( transformationId, stepId, i, "rule_mask_character", rule.getMaskCharacter() );
      rep.saveStepAttribute( transformationId, stepId, i, "rule_setting", rule.getSetting() );
      rep.saveStepAttribute( transformationId, stepId, i, "rule_output_field", rule.getOutputField() );
    }
  }

  @Override
  public void readRep( Repository rep, IMetaStore metaStore, ObjectId stepId, List<DatabaseMeta> databases )
    throws KettleException {
    secretKey = Encr.decryptPasswordOptionallyEncrypted( rep.getStepAttributeString( stepId, "secret_key" ) );
    int count = rep.countNrStepAttributes( stepId, "rule_field" );
    rules = new MaskingRule[ count ];
    for ( int i = 0; i < count; i++ ) {
      MaskingRule rule = new MaskingRule();
      rule.setField( rep.getStepAttributeString( stepId, i, "rule_field" ) );
      rule.setMethod( rep.getStepAttributeString( stepId, i, "rule_method" ) );
      rule.setKeepFirst( rep.getStepAttributeString( stepId, i, "rule_keep_first" ) );
      rule.setKeepLast( rep.getStepAttributeString( stepId, i, "rule_keep_last" ) );
      rule.setMaskCharacter( rep.getStepAttributeString( stepId, i, "rule_mask_character" ) );
      rule.setSetting( rep.getStepAttributeString( stepId, i, "rule_setting" ) );
      rule.setOutputField( rep.getStepAttributeString( stepId, i, "rule_output_field" ) );
      rules[ i ] = rule;
    }
  }

  @Override
  public void check( List<CheckResultInterface> remarks, TransMeta transMeta, StepMeta stepMeta,
                     RowMetaInterface prev, String[] input, String[] output, RowMetaInterface info,
                     VariableSpace space, Repository repository, IMetaStore metaStore ) {
    if ( rules.length == 0 ) {
      remarks.add( new CheckResult( CheckResultInterface.TYPE_RESULT_WARNING,
        BaseMessages.getString( PKG, "DataMasking.Check.NoRules" ), stepMeta ) );
    }
    if ( needsKey() && Const.isEmpty( space.environmentSubstitute( secretKey ) ) ) {
      remarks.add( new CheckResult( CheckResultInterface.TYPE_RESULT_ERROR,
        BaseMessages.getString( PKG, "DataMasking.Error.NoKey" ), stepMeta ) );
    }
    if ( prev != null && prev.size() > 0 ) {
      try {
        resolve( prev.clone(), stepMeta.getName(), space );
        remarks.add( new CheckResult( CheckResultInterface.TYPE_RESULT_OK,
          BaseMessages.getString( PKG, "DataMasking.Check.RulesOk" ), stepMeta ) );
      } catch ( KettleStepException e ) {
        remarks.add( new CheckResult( CheckResultInterface.TYPE_RESULT_ERROR, e.getSuperMessage(), stepMeta ) );
      }
    }
  }

  @Override
  public StepInterface getStep( StepMeta stepMeta, StepDataInterface stepDataInterface, int copyNr,
                                TransMeta transMeta, Trans trans ) {
    return new DataMasking( stepMeta, stepDataInterface, copyNr, transMeta, trans );
  }

  @Override
  public StepDataInterface getStepData() {
    return new DataMaskingData();
  }

  @Override
  public String getDialogClassName() {
    return "com.crosswalkdata.di.ui.trans.steps.datamasking.DataMaskingDialog";
  }

  public String getSecretKey() {
    return secretKey;
  }

  public void setSecretKey( String secretKey ) {
    this.secretKey = secretKey;
  }

  public MaskingRule[] getRules() {
    return rules;
  }

  public void setRules( MaskingRule[] rules ) {
    this.rules = rules == null ? new MaskingRule[ 0 ] : rules;
  }
}
