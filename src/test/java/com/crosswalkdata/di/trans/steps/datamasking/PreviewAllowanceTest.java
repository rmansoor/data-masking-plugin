package com.crosswalkdata.di.trans.steps.datamasking;

import org.junit.After;
import org.junit.BeforeClass;
import org.junit.Test;
import org.pentaho.di.core.BlockingRowSet;
import org.pentaho.di.core.KettleEnvironment;
import org.pentaho.di.core.row.RowMeta;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.core.row.value.ValueMetaInteger;
import org.pentaho.di.trans.Trans;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStep;
import org.pentaho.di.trans.step.RowAdapter;
import org.pentaho.di.trans.step.StepMeta;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;

/** CWDI-162/163: what each step does in a Spoon preview and a real run, licensed or not. */
public class PreviewAllowanceTest {

  @BeforeClass
  public static void init() throws Exception {
    KettleEnvironment.init( false );
  }

  @After
  public void restore() {
    PluginLicenseTestSupport.reset();
  }

  private static RowMetaInterface layout() {
    RowMeta rm = new RowMeta();
    rm.addValueMeta( new ValueMetaInteger( "n" ) );
    return rm;
  }

  /** Sends 500 rows through the step's putRow and counts those that leave it. */
  private static int sent( BaseStep step ) throws Exception {
    AtomicInteger out = new AtomicInteger();
    step.addRowListener( new RowAdapter() {
      @Override
      public void rowWrittenEvent( RowMetaInterface rowMeta, Object[] row ) {
        out.incrementAndGet();
      }
    } );
    for ( long i = 0; i < 500; i++ ) {
      step.putRow( layout(), new Object[] { i } );
    }
    return out.get();
  }

  /** Feeds 500 rows into the step's input and counts those its getRow hands to the step. */
  private static int read( BaseStep step ) throws Exception {
    BlockingRowSet in = new BlockingRowSet( 1000 );
    in.setRowMeta( layout() );
    for ( long i = 0; i < 500; i++ ) {
      in.putRow( layout(), new Object[] { i } );
    }
    in.setDone();
    step.addRowSetToInputRowSets( in );
    int n = 0;
    while ( step.getRow() != null ) {
      n++;
    }
    return n;
  }

  private static com.crosswalkdata.di.trans.steps.datamasking.DataMasking dataMasking( boolean preview ) {
    com.crosswalkdata.di.trans.steps.datamasking.DataMaskingMeta meta = new com.crosswalkdata.di.trans.steps.datamasking.DataMaskingMeta();
    meta.setDefault();
    TransMeta transMeta = new TransMeta();
    StepMeta stepMeta = new StepMeta( "Data Masking", meta );
    transMeta.addStep( stepMeta );
    Trans trans = new Trans( transMeta );
    trans.setPreview( preview );
    trans.setRunning( true ); // putRow waits for a running transformation
    com.crosswalkdata.di.trans.steps.datamasking.DataMasking step = new com.crosswalkdata.di.trans.steps.datamasking.DataMasking( stepMeta, new com.crosswalkdata.di.trans.steps.datamasking.DataMaskingData(), 0, transMeta, trans );
    step.init( meta, step.getStepDataInterface() ); // the license decision is made first; other settings may be incomplete
    return step;
  }

  @Test
  public void dataMaskingNotLicensedPreviewIsCapped() throws Exception {
    PluginLicenseTestSupport.deny( "Plugin not purchased" );
    assertEquals( 100, sent( dataMasking( true ) ) );
  }

  @Test
  public void dataMaskingLicensedPreviewIsFull() throws Exception {
    PluginLicenseTestSupport.allow();
    assertEquals( 500, sent( dataMasking( true ) ) );
  }

  @Test
  public void dataMaskingNotLicensedRealRunIsRefused() {
    PluginLicenseTestSupport.deny( "Plugin not purchased" );
    assertEquals( 1, dataMasking( false ).getErrors() );
  }

  @Test
  public void dataMaskingWithoutTheLicensingRuntimePreviewIsCapped() throws Exception {
    PluginLicenseTestSupport.missingRuntime(); // PDI CE: design and a 100-row preview (decision 5)
    assertEquals( 100, sent( dataMasking( true ) ) );
  }
}
