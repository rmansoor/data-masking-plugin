package com.crosswalkdata.di.ui.trans.steps.datamasking;

import com.crosswalkdata.di.trans.steps.datamasking.DataMaskingMeta;
import com.crosswalkdata.di.trans.steps.datamasking.MaskingMethod;
import com.crosswalkdata.di.trans.steps.datamasking.MaskingRule;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.ModifyListener;
import org.eclipse.swt.events.ShellAdapter;
import org.eclipse.swt.events.ShellEvent;
import org.eclipse.swt.layout.FormAttachment;
import org.eclipse.swt.layout.FormData;
import org.eclipse.swt.layout.FormLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Text;
import org.pentaho.di.core.Const;
import org.pentaho.di.core.exception.KettleException;
import org.pentaho.di.core.row.RowMetaInterface;
import org.pentaho.di.i18n.BaseMessages;
import org.pentaho.di.trans.TransMeta;
import org.pentaho.di.trans.step.BaseStepMeta;
import org.pentaho.di.trans.step.StepDialogInterface;
import org.pentaho.di.ui.core.dialog.ErrorDialog;
import org.pentaho.di.ui.core.widget.ColumnInfo;
import org.pentaho.di.ui.core.widget.PasswordTextVar;
import org.pentaho.di.ui.core.widget.TableView;
import org.pentaho.di.ui.trans.step.BaseStepDialog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Settings dialog of the "Data Masking" step. */
public class DataMaskingDialog extends BaseStepDialog implements StepDialogInterface {

  private static final Class<?> PKG = DataMaskingMeta.class;

  private final DataMaskingMeta input;
  private PasswordTextVar wSecretKey;
  private TableView wRules;
  private ColumnInfo fieldColumn;

  public DataMaskingDialog( Shell parent, Object in, TransMeta transMeta, String stepname ) {
    super( parent, (BaseStepMeta) in, transMeta, stepname );
    input = (DataMaskingMeta) in;
  }

  private static String msg( String key ) {
    return BaseMessages.getString( PKG, key );
  }

  @Override
  public String open() {
    Shell parent = getParent();
    Display display = parent.getDisplay();
    shell = new Shell( parent, SWT.DIALOG_TRIM | SWT.RESIZE | SWT.MIN | SWT.MAX );
    props.setLook( shell );
    setShellImage( shell, input );
    ModifyListener lsMod = e -> input.setChanged();
    changed = input.hasChanged();

    FormLayout layout = new FormLayout();
    layout.marginWidth = Const.FORM_MARGIN;
    layout.marginHeight = Const.FORM_MARGIN;
    shell.setLayout( layout );
    shell.setText( msg( "DataMaskingDialog.Shell.Title" ) );
    int margin = Const.MARGIN;

    FormRows rows = new FormRows( shell, props, null );
    wStepname = rows.row( msg( "System.Label.StepName" ), new Text( shell, SWT.SINGLE | SWT.LEFT | SWT.BORDER ) );
    wStepname.setText( stepname );
    wStepname.addModifyListener( lsMod );
    wSecretKey = rows.row( msg( "DataMaskingDialog.SecretKey.Label" ),
      new PasswordTextVar( transMeta, shell, SWT.SINGLE | SWT.LEFT | SWT.BORDER ) );
    wSecretKey.setToolTipText( msg( "DataMaskingDialog.SecretKey.Tooltip" ) );
    wSecretKey.addModifyListener( lsMod );

    wOK = new Button( shell, SWT.PUSH );
    wOK.setText( msg( "System.Button.OK" ) );
    wGet = new Button( shell, SWT.PUSH );
    wGet.setText( msg( "System.Button.GetFields" ) );
    wCancel = new Button( shell, SWT.PUSH );
    wCancel.setText( msg( "System.Button.Cancel" ) );
    setButtonPositions( new Button[] { wOK, wGet, wCancel }, margin, null );
    org.eclipse.swt.widgets.Control wLicense = com.crosswalkdata.di.trans.steps.datamasking.LicenseBanner.above( shell, wOK, margin );

    Label wlRules = new Label( shell, SWT.LEFT );
    wlRules.setText( msg( "DataMaskingDialog.Rules.Label" ) );
    props.setLook( wlRules );
    FormData fdlRules = new FormData();
    fdlRules.left = new FormAttachment( 0, 0 );
    fdlRules.top = new FormAttachment( rows.last(), margin * 2 );
    wlRules.setLayoutData( fdlRules );

    Label wHelp = new Label( shell, SWT.LEFT | SWT.WRAP );
    wHelp.setText( msg( "DataMaskingDialog.Help" ) );
    props.setLook( wHelp );
    FormData fdHelp = new FormData();
    fdHelp.left = new FormAttachment( 0, 0 );
    fdHelp.right = new FormAttachment( 100, 0 );
    fdHelp.bottom = new FormAttachment( wLicense, -margin * 2 );
    wHelp.setLayoutData( fdHelp );

    fieldColumn = new ColumnInfo( msg( "DataMaskingDialog.Rules.Field" ), ColumnInfo.COLUMN_TYPE_CCOMBO,
      new String[] { "" }, false );
    ColumnInfo[] columns = {
      fieldColumn,
      new ColumnInfo( msg( "DataMaskingDialog.Rules.Method" ), ColumnInfo.COLUMN_TYPE_CCOMBO, MaskingMethod.codes(),
        true ),
      new ColumnInfo( msg( "DataMaskingDialog.Rules.KeepFirst" ), ColumnInfo.COLUMN_TYPE_TEXT, false ),
      new ColumnInfo( msg( "DataMaskingDialog.Rules.KeepLast" ), ColumnInfo.COLUMN_TYPE_TEXT, false ),
      new ColumnInfo( msg( "DataMaskingDialog.Rules.MaskCharacter" ), ColumnInfo.COLUMN_TYPE_TEXT, false ),
      new ColumnInfo( msg( "DataMaskingDialog.Rules.Setting" ), ColumnInfo.COLUMN_TYPE_TEXT, false ),
      new ColumnInfo( msg( "DataMaskingDialog.Rules.OutputField" ), ColumnInfo.COLUMN_TYPE_TEXT, false ) };
    columns[ 5 ].setToolTip( msg( "DataMaskingDialog.Rules.Setting.Tooltip" ) );
    columns[ 5 ].setUsingVariables( true );
    columns[ 6 ].setToolTip( msg( "DataMaskingDialog.Rules.OutputField.Tooltip" ) );
    wRules = new TableView( transMeta, shell, SWT.BORDER | SWT.FULL_SELECTION | SWT.MULTI, columns,
      input.getRules().length, lsMod, props );
    FormData fdRules = new FormData();
    fdRules.left = new FormAttachment( 0, 0 );
    fdRules.top = new FormAttachment( wlRules, margin );
    fdRules.right = new FormAttachment( 100, 0 );
    fdRules.bottom = new FormAttachment( wHelp, -margin );
    wRules.setLayoutData( fdRules );

    loadFieldNames();
    wOK.addListener( SWT.Selection, e -> ok() );
    wGet.addListener( SWT.Selection, e -> getFields() );
    wCancel.addListener( SWT.Selection, e -> cancel() );
    shell.addShellListener( new ShellAdapter() {
      @Override
      public void shellClosed( ShellEvent e ) {
        cancel();
      }
    } );

    populate();
    setSize();
    input.setChanged( changed );
    shell.open();
    while ( !shell.isDisposed() ) {
      if ( !display.readAndDispatch() ) {
        display.sleep();
      }
    }
    return stepname;
  }

  private void loadFieldNames() {
    try {
      RowMetaInterface previous = transMeta.getPrevStepFields( stepname );
      String[] names = previous == null ? new String[ 0 ] : previous.getFieldNames();
      Arrays.sort( names, String.CASE_INSENSITIVE_ORDER );
      fieldColumn.setComboValues( names );
    } catch ( KettleException e ) {
      logError( "Unable to read the incoming fields", e );
    }
  }

  private void populate() {
    wStepname.selectAll();
    wSecretKey.setText( Const.NVL( input.getSecretKey(), "" ) );
    wRules.removeAll();
    for ( MaskingRule rule : input.getRules() ) {
      wRules.add( Const.NVL( rule.getField(), "" ), Const.NVL( rule.getMethod(), "" ),
        Const.NVL( rule.getKeepFirst(), "" ), Const.NVL( rule.getKeepLast(), "" ),
        Const.NVL( rule.getMaskCharacter(), "" ), Const.NVL( rule.getSetting(), "" ),
        Const.NVL( rule.getOutputField(), "" ) );
    }
    wRules.removeEmptyRows();
    wRules.setRowNums();
    wRules.optWidth( true );
  }

  private void getInfo( DataMaskingMeta meta ) {
    meta.setSecretKey( wSecretKey.getText() );
    List<MaskingRule> rules = new ArrayList<>();
    for ( int i = 0; i < wRules.nrNonEmpty(); i++ ) {
      TableItem item = wRules.getNonEmpty( i );
      MaskingRule rule = new MaskingRule( item.getText( 1 ), item.getText( 2 ) );
      rule.setKeepFirst( item.getText( 3 ) );
      rule.setKeepLast( item.getText( 4 ) );
      rule.setMaskCharacter( item.getText( 5 ) );
      rule.setSetting( item.getText( 6 ) );
      rule.setOutputField( item.getText( 7 ) );
      rules.add( rule );
    }
    meta.setRules( rules.toArray( new MaskingRule[ 0 ] ) );
  }

  /** Adds a rule row per incoming field; the user then picks a method for the sensitive ones and deletes the rest. */
  private void getFields() {
    try {
      RowMetaInterface previous = transMeta.getPrevStepFields( stepname );
      if ( previous != null && !previous.isEmpty() ) {
        getFieldsFromPrevious( previous, wRules, 1, new int[] { 1 }, new int[] {}, -1, -1, null );
      }
    } catch ( KettleException e ) {
      new ErrorDialog( shell, msg( "DataMaskingDialog.Shell.Title" ), e.getMessage(), e );
    }
  }

  private void ok() {
    if ( Const.isEmpty( wStepname.getText() ) ) {
      return;
    }
    stepname = wStepname.getText();
    getInfo( input );
    input.setChanged();
    dispose();
  }

  private void cancel() {
    stepname = null;
    input.setChanged( changed );
    dispose();
  }
}
