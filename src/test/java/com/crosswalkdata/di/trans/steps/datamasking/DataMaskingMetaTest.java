package com.crosswalkdata.di.trans.steps.datamasking;

import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.di.core.KettleClientEnvironment;
import org.pentaho.di.core.exception.KettleStepException;
import org.pentaho.di.core.row.RowMeta;
import org.pentaho.di.core.row.ValueMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaDate;
import org.pentaho.di.core.row.value.ValueMetaInteger;
import org.pentaho.di.core.row.value.ValueMetaString;
import org.pentaho.di.core.variables.Variables;
import org.pentaho.di.core.xml.XMLHandler;
import org.pentaho.metastore.api.IMetaStore;
import org.w3c.dom.Node;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class DataMaskingMetaTest {

  @BeforeClass
  public static void initKettle() throws Exception {
    KettleClientEnvironment.init();
  }

  private static DataMaskingMeta meta( MaskingRule... rules ) {
    DataMaskingMeta meta = new DataMaskingMeta();
    meta.setDefault();
    meta.setRules( rules );
    return meta;
  }

  @Test
  public void settingsSurviveXmlAndTheKeyIsNotStoredInPlainText() throws Exception {
    MaskingRule card = new MaskingRule( "card", "partial" );
    card.setKeepLast( "4" );
    card.setMaskCharacter( "#" );
    MaskingRule email = new MaskingRule( "email", "hash" );
    email.setSetting( "16" );
    email.setOutputField( "email_key" );
    DataMaskingMeta meta = meta( card, email );
    meta.setSecretKey( "s3cret-masking-key" );

    String xml = meta.getXML();
    assertFalse( "the secret key must not appear in plain text", xml.contains( "s3cret-masking-key" ) );

    Node step = XMLHandler.getSubNode( XMLHandler.loadXMLString( "<step>" + xml + "</step>" ), "step" );
    DataMaskingMeta loaded = new DataMaskingMeta();
    loaded.loadXML( step, null, (IMetaStore) null );
    assertEquals( "s3cret-masking-key", loaded.getSecretKey() );
    assertEquals( 2, loaded.getRules().length );
    assertEquals( "#", loaded.getRules()[ 0 ].getMaskCharacter() );
    assertEquals( "email_key", loaded.getRules()[ 1 ].getOutputField() );
  }

  @Test
  public void aVariableKeyIsStoredAsTheVariable() {
    DataMaskingMeta meta = meta( new MaskingRule( "x", "hash" ) );
    meta.setSecretKey( "${MASKING_KEY}" );
    assertTrue( meta.getXML().contains( "${MASKING_KEY}" ) );
  }

  @Test
  public void textMethodsChangeTheTypeAndOutputFieldsAreAdded() throws Exception {
    RowMeta row = new RowMeta();
    row.addValueMeta( new ValueMetaInteger( "customer_id" ) );
    row.addValueMeta( new ValueMetaString( "email" ) );
    row.addValueMeta( new ValueMetaDate( "birth_date" ) );
    MaskingRule id = new MaskingRule( "customer_id", "pseudonym" );
    MaskingRule mail = new MaskingRule( "email", "hash" );
    mail.setOutputField( "email_key" );
    MaskingRule birth = new MaskingRule( "birth_date", "generalize_date" );

    meta( id, mail, birth ).getFields( row, "mask", null, null, new Variables(), null, null );

    assertArrayEquals( new String[] { "customer_id", "email", "birth_date", "email_key" }, row.getFieldNames() );
    assertEquals( "pseudonym output is text", ValueMetaInterface.TYPE_STRING, row.getValueMeta( 0 ).getType() );
    assertEquals( "the original email is kept when the output goes elsewhere", ValueMetaInterface.TYPE_STRING,
      row.getValueMeta( 1 ).getType() );
    assertEquals( "generalized dates stay dates", ValueMetaInterface.TYPE_DATE, row.getValueMeta( 2 ).getType() );
  }

  @Test
  public void wrongTypesAndUnknownFieldsAreReported() {
    RowMeta row = new RowMeta();
    row.addValueMeta( new ValueMetaString( "name" ) );
    for ( MaskingRule rule : new MaskingRule[] { new MaskingRule( "name", "generalize_date" ),
      new MaskingRule( "name", "bucket_number" ), new MaskingRule( "missing", "redact" ),
      new MaskingRule( "name", "encrypt" ) } ) {
      try {
        meta( rule ).getFields( row.clone(), "mask", null, null, new Variables(), null, null );
        fail( rule.getField() + "/" + rule.getMethod() + " should be rejected" );
      } catch ( KettleStepException expected ) {
        // reported clearly
      }
    }
  }

  @Test
  public void onlyHashAndPseudonymNeedAKey() {
    assertFalse( meta( new MaskingRule( "a", "partial" ), new MaskingRule( "b", "redact" ) ).needsKey() );
    assertTrue( meta( new MaskingRule( "a", "partial" ), new MaskingRule( "b", "pseudonym" ) ).needsKey() );
  }
}
