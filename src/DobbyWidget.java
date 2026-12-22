package app.uprex.dobby;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
public class DobbyWidget extends AppWidgetProvider {
    static ComponentName component(Context c){return new ComponentName(c,DobbyWidget.class);}
    static void refresh(Context c){
        AppWidgetManager mgr=AppWidgetManager.getInstance(c);
        new DobbyWidget().onUpdate(c,mgr,mgr.getAppWidgetIds(component(c)));
    }
    static int id(Context c,String name,String kind){return c.getResources().getIdentifier(name,kind,c.getPackageName());}
    @Override public void onUpdate(Context c,AppWidgetManager mgr,int[] ids){
        if(ids.length==0)return;
        RemoteViews view=new RemoteViews(c.getPackageName(),id(c,"quick","layout"));
        String[] names={"face","voice","tasks","meet"};
        for(int i=0;i<names.length;i++){
            Intent open=new Intent(c,WidgetAction.class).setAction(names[i]).addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY);
            view.setOnClickPendingIntent(id(c,names[i],"id"),PendingIntent.getActivity(c,i+20,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        }
        view.setTextViewText(id(c,"voice","id"),Listener.running?"Talk":"Open");
        mgr.updateAppWidget(ids,view);
    }
    static void pin(MainActivity a){
        AppWidgetManager manager=AppWidgetManager.getInstance(a);
        if(!manager.isRequestPinAppWidgetSupported()||!manager.requestPinAppWidget(component(a),null,null))
            a.dashboard.detail("Add Dobby","Touch and hold your home screen, open Widgets and choose Dobby.");
    }
}
