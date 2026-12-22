package app.uprex.dobby;
import android.app.Activity;
import android.content.Intent;
public class WidgetAction extends Activity {
    static volatile String target;
    @Override protected void onCreate(android.os.Bundle state){
        super.onCreate(state);
        target=getIntent().getAction();
        startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
}
