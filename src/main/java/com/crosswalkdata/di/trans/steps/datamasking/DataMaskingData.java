package com.crosswalkdata.di.trans.steps.datamasking;

import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.trans.step.BaseStepData;
import org.pentaho.di.trans.step.StepDataInterface;

/** Run-time state of one copy of the Data Masking step. */
public class DataMaskingData extends BaseStepData implements StepDataInterface {
  RowMetaInterface outputRowMeta;
  DataMaskingMeta.ResolvedRule[] rules;
  DataMasking.Masker[] maskers;
  /** The decrypted secret key, only when a rule needs it. Never logged. */
  byte[] key;
}
