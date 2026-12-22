package app.uprex.dobby;
import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
final class Panel extends Dialog {
    final LinearLayout list;
    final Dashboard ui;
    Panel(Dashboard d,String title){
        super(d.a,android.R.style.Theme_Material_Dialog_NoActionBar);
        ui=d;
        Window w=getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setDimAmount(d.a.dark?.5f:.28f);
        w.setGravity(Gravity.BOTTOM);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout shell=d.column();
        shell.setBackground(new Look.Frost(d.a.getWindow().getDecorView(),shell,d.a.dark,d.d(32),0));
        shell.setPadding(d.d(18),d.d(10),d.d(18),d.d(18));
        View grip=new View(d.a);
        grip.setBackground(Look.round(Look.fade(d.soft,90),d.d(2)));
        LinearLayout.LayoutParams g=new LinearLayout.LayoutParams(d.d(40),d.d(4));g.gravity=Gravity.CENTER_HORIZONTAL;g.bottomMargin=d.d(6);
        shell.addView(grip,g);
        LinearLayout bar=d.row();shell.addView(bar);
        TextView heading=d.label(bar,title,22,d.ink,true);
        heading.setMaxLines(2);
        View close=new View(d.a);bar.addView(close);
        d.face(close,"close",d.soft,d.pane(22),44);
        close.setContentDescription("Close");
        close.setOnClickListener(v->dismiss());
        ScrollView content=new ScrollView(d.a);content.setVerticalScrollBarEnabled(false);
        list=d.column();content.addView(list);
        shell.addView(content,new LinearLayout.LayoutParams(-1,-2,1));
        w.setDecorFitsSystemWindows(false);
        WindowManager.LayoutParams place=w.getAttributes();
        place.setFitInsetsTypes(WindowInsets.Type.statusBars());
        w.setAttributes(place);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.setNavigationBarContrastEnforced(false);
        shell.setOnApplyWindowInsetsListener((v,insets)->{
            Insets edge=insets.getInsets(WindowInsets.Type.navigationBars()|WindowInsets.Type.ime());
            v.setPadding(d.d(18),d.d(10),d.d(18),d.d(16)+edge.bottom);
            return WindowInsets.CONSUMED;
        });
        setContentView(shell);
        setCanceledOnTouchOutside(true);
        w.setLayout(-1,-2);
        w.setWindowAnimations(android.R.style.Animation_InputMethod);
    }
    void note(String s){
        TextView t=ui.label(ui.card(list),s,16,ui.ink,false);
        t.setLineSpacing(ui.d(4),1);t.setTextIsSelectable(true);
    }
    Button action(String title,int color,Runnable task){return ui.a.button(list,title,color,task);}
    void confirm(String title,String message,Runnable task){
        Panel review=new Panel(ui,title);review.note(message);
        review.action("Delete",0xff49333c,()->{review.dismiss();dismiss();task.run();});
        review.action("Cancel",0,review::dismiss);review.show();
    }
    static void reminder(MainActivity a,String initial){
        Dashboard d=a.dashboard;
        Panel p=new Panel(d,"Tasks & memory");
        LinearLayout box=d.card(p.list);
        EditText title=a.add(box,new EditText(a),"",17);
        title.setText(initial);title.setHint("What should I remember?");
        title.setBackground(null);title.setMinHeight(a.dp(48));title.setMaxLines(4);
        java.time.ZonedDateTime later=java.time.ZonedDateTime.now().plusHours(1);
        EditText[] fields=new EditText[2];
        d.label(box,"Reminder time  ·  24 hour",14,d.soft,true);
        LinearLayout time=d.row();box.addView(time);
        for(int i=0;i<2;i++){
            EditText field=new EditText(a);
            field.setTextColor(a.primary);field.setTextSize(26);
            field.setGravity(Gravity.CENTER);
            field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2)});
            field.setContentDescription(i==0?"Hour":"Minute");
            field.setText(String.format(java.util.Locale.US,"%02d",i==0?later.getHour():later.getMinute()));
            field.setSelectAllOnFocus(true);
            GradientDrawable bg=new GradientDrawable();bg.setColor(a.tint);bg.setCornerRadius(a.dp(16));field.setBackground(bg);
            field.setMinHeight(a.dp(58));d.move(field,time);fields[i]=field;
            if(i==0){TextView sep=d.label(time,":",25,d.soft,true);sep.setGravity(Gravity.CENTER);sep.setLayoutParams(new LinearLayout.LayoutParams(a.dp(34),-2));}
        }
        String[] every={"Does not repeat","Every day","Every weekday","Every week","Every month"};
        int[] chosen={0};
        Button[] repeat=new Button[1];
        repeat[0]=a.button(box,"Repeat: "+every[0].toLowerCase(java.util.Locale.ROOT),0,()->new Look.Ask(a).setTitle("Repeat").setItems(every,(x,k)->{chosen[0]=k;repeat[0].setText("Repeat: "+every[k].toLowerCase(java.util.Locale.ROOT));}).show());
        TextView error=d.label(box,"A time that has passed starts tomorrow. Weekly and monthly reminders keep the day of the first one.",13,d.soft,false);
        a.button(box,"Save reminder",0xff08695f,()->{
            String text=title.getText().toString().trim();
            if(text.isEmpty()){error.setText("Enter a task first.");return;}
            try{
                int h=Integer.parseInt(fields[0].getText().toString()),m=Integer.parseInt(fields[1].getText().toString());
                java.time.ZonedDateTime now=java.time.ZonedDateTime.now(),when=now.withHour(h).withMinute(m).withSecond(0).withNano(0);
                if(!when.isAfter(now))when=when.plusDays(1);
                long at=when.toInstant().toEpochMilli();
                String clash=Clash.busy(a,at,text);
                String rule=new String[]{null,"daily","weekly:1,2,3,4,5","weekly:"+when.getDayOfWeek().getValue(),"monthly:"+when.getDayOfMonth()}[chosen[0]];
                if(rule!=null) at=Repeat.next(rule,when.toLocalTime(),now).toInstant().toEpochMilli();
                a.answer.setText(a.memory.add(text,at,rule));p.dismiss();
                if(clash!=null) a.dashboard.detail("Reminder saved",clash);
            }catch(java.time.DateTimeException|NumberFormatException e){error.setText("Use an hour from 00 to 23 and minutes from 00 to 59.");}
        });
        a.button(box,"Save as note",0,()->{
            String text=title.getText().toString().trim();
            if(text.isEmpty()){error.setText("Enter a note first.");return;}
            a.answer.setText(a.memory.add(text,0,false));p.dismiss();
        });
        java.util.List<Memory.Entry> items=a.memory.all();
        if(!items.isEmpty())d.label(p.list,"Saved  ·  "+items.size(),16,d.ink,true);
        for(Memory.Entry entry:items){
            LinearLayout row=d.card(p.list);
            d.label(row,entry.label(),13,d.accent,true);
            d.label(row,Memory.tidy(entry.text),16,d.ink,false);
            LinearLayout actions=d.row();row.addView(actions);
            if(entry.due>0&&!entry.done)d.chip(actions,"Done",true,()->{a.memory.finish(entry.id,false);p.dismiss();a.entries();});
            d.chip(actions,"Delete",false,()->p.confirm("Delete entry?","This also removes the item from your next local backup.",()->{a.memory.finish(entry.id,true);a.entries();}));
        }
        p.show();
    }
}
