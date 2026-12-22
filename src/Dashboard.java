package app.uprex.dobby;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.io.*;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class Dashboard {
    final MainActivity a;
    final LinearLayout page, body, preferences, chat, today;
    final ScrollView scroll;
    final TextView[] tabs=new TextView[7];
    final LinearLayout composer,turns;
    final Button fresh;
    final LinearLayout starters;
    int shownRevision=-1;
    String shownLast="";
    final Agent agent;
    final Board board;
    final Button menu,model;
    int selected;
    Button meeting,pause,drop;
    final FrameLayout hero;
    final int accent,ink,soft;
    Dashboard(MainActivity activity,LinearLayout settings) {
        a=activity;
        agent=new Agent(this);
        board=new Board(this);
        accent=a.accent;ink=a.primary;soft=a.secondary;
        preferences=settings;
        page=column();
        page.setBackground(new Look.Glow(a.paper,a.dark));
        LinearLayout bar=row();
        page.setOnApplyWindowInsetsListener((v,insets)->{
            Insets edge=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime()|WindowInsets.Type.displayCutout());
            v.setPadding(edge.left,edge.top,edge.right,edge.bottom);
            // Leave the room for the conversation while typing.
            bar.setVisibility(insets.isVisible(WindowInsets.Type.ime())?View.GONE:View.VISIBLE);
            return WindowInsets.CONSUMED;
        });
        LinearLayout header=row();
        header.setPadding(d(12),d(8),d(14),d(6));
        menu=a.button(header,"",0,this::drawer);
        face(menu,"menu",ink,pane(22),44);
        menu.setContentDescription("Chats and more");
        LinearLayout middle=row();
        header.addView(middle,new LinearLayout.LayoutParams(0,d(44),1));
        model=a.button(middle,"",0,this::models);
        model.setTextColor(ink);model.setTextSize(16);model.setSingleLine(true);model.setEllipsize(android.text.TextUtils.TruncateAt.END);model.setMinimumWidth(0);model.setMinWidth(0);
        model.setBackground(Look.press(pane(22),Look.fade(accent,50)));
        model.setPadding(d(16),0,d(12),0);
        model.setCompoundDrawablePadding(d(4));
        model.setCompoundDrawablesRelativeWithIntrinsicBounds(null,null,new Icon("down",soft,d(16)),null);
        LinearLayout.LayoutParams pick=new LinearLayout.LayoutParams(-2,d(44));pick.setMarginStart(d(10));
        model.setLayoutParams(pick);
        a.wake=(Button)detach(a.wake);
        a.wake.setText("");
        header.addView(a.wake);
        fresh=a.button(header,"",0,a::newChat);
        face(fresh,"edit",accent,Look.round(a.tint,d(22)),44);
        fresh.setContentDescription("New chat");
        ((LinearLayout.LayoutParams)fresh.getLayoutParams()).setMarginStart(d(8));
        Button gear=a.button(header,"",0,()->open(3));
        face(gear,"sliders",ink,pane(22),44);
        gear.setContentDescription("Open settings");
        ((LinearLayout.LayoutParams)gear.getLayoutParams()).setMarginStart(d(8));
        page.addView(header);
        scroll=new ScrollView(a);
        body=column();
        body.setPadding(d(16),d(4),d(16),d(24));
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setVerticalFadingEdgeEnabled(true);scroll.setFadingEdgeLength(d(22));
        scroll.setFillViewport(true);
        scroll.addView(body);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        bar.setPadding(d(6),0,d(6),0);
        String[] names={"Chat","Meetings","60 days","Settings","Tasks","Agent","Spaces"};
        for(int i:new int[]{0,6,4,5,1}) {
            final int index=i;
            tabs[i]=new TextView(a);
            tabs[i].setText(names[i]);tabs[i].setTextSize(12);tabs[i].setTypeface(Look.medium());
            tabs[i].setGravity(Gravity.CENTER);
            tabs[i].setCompoundDrawablePadding(d(3));
            tabs[i].setPadding(0,d(6),0,d(2));tabs[i].setIncludeFontPadding(true);
            tabs[i].setOnClickListener(v->open(index));
            bar.addView(tabs[i],new LinearLayout.LayoutParams(0,d(64),1));
        }
        composer=column();
        composer.setPadding(d(14),d(4),d(14),d(6));
        page.addView(composer);
        bar.setBackground(pane(32));
        LinearLayout.LayoutParams dock=new LinearLayout.LayoutParams(-1,-2);dock.setMargins(d(16),d(2),d(16),d(6));
        page.addView(bar,dock);
        today=column();
        hero=new FrameLayout(a);
        LinearLayout info=column();
        info.setGravity(Gravity.CENTER_HORIZONTAL);
        Mark mark=new Mark(a);
        mark.setContentDescription("Dobby");
        mark.halo=true;
        boolean big=a.getResources().getConfiguration().fontScale>1.1f;
        info.addView(mark,new LinearLayout.LayoutParams(d(big?76:148),d(big?76:148)));
        int hour=LocalTime.now().getHour();
        String name=a.memory.store.getString("name","").trim();
        hello=label(info,(hour<5?"Hello there":hour<12?"Good morning":hour<17?"Good afternoon":"Good evening")+(name.isEmpty()?"":", "+name),30,ink,true);
        hello.setGravity(Gravity.CENTER);
        label(info,"What can I do for you?",17,soft,false).setGravity(Gravity.CENTER);
        a.answer.setGravity(Gravity.CENTER);
        a.answer.setTextIsSelectable(true);
        a.answer.setText("");
        move(a.answer,info);
        a.answer.setVisibility(View.GONE);
        starters=column();
        LinearLayout.LayoutParams wide=new LinearLayout.LayoutParams(-1,-2);wide.topMargin=d(14);
        info.addView(starters,wide);
        String[][] ideas={{"sun","What’s the weather today?"},{"flag","Help me plan a weekend trip"},{"drop","Track water 8 glasses a day"},{"slides","Create a slide deck about our plans"}};
        int[] shades={Look.AMBER,Look.CORAL,Look.BLUE,Look.VIOLET};
        // Cards grow with the text size.
        float scale=a.getResources().getConfiguration().fontScale;
        int rows=scale>1.1f?3:2;
        LinearLayout pair=null;
        for(int i=0;i<4;i++) {
            if(i%2==0) {pair=row();pair.setBaselineAligned(false);starters.addView(pair);}
            String idea=ideas[i][1];
            LinearLayout box=card(pair);
            box.setLayoutParams(new LinearLayout.LayoutParams(0,d(62)+Math.round(d(28)*rows*scale),1));
            ((LinearLayout.LayoutParams)box.getLayoutParams()).setMargins(d(4),d(4),d(4),d(4));
            tile(box,ideas[i][0],shades[i],36);
            TextView v=label(box,idea,15,ink,false);
            v.setMaxLines(rows);v.setEllipsize(android.text.TextUtils.TruncateAt.END);
            box.setContentDescription(idea);
            tap(box,()->{a.question.setText(idea);a.question.setSelection(idea.length());a.question.requestFocus();});
        }
        info.setPadding(0,d(10),0,d(12));
        hero.addView(info,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));
        Switch inbox=a.add(preferences,new Switch(a),"Save new Gmail previews",16);
        inbox.setChecked(a.memory.store.getBoolean("inbox",false));
        a.add(preferences,new TextView(a),"Android notification access is broad. Dobby filters for Gmail and stores new previews locally. Turn off to stop saving.",13);
        inbox.setOnCheckedChangeListener((v,on)->{
            a.memory.store.edit().putBoolean("inbox",on).apply();
            if(on) a.startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        });
        a.button(preferences,"Connect phone calendar",0xff25475f,()->a.requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR},8));
        preferences.removeView(a.summary);
        turns=column();
        chat=row();
        a.question.setHint("Message Dobby");
        a.question.setBackground(null);
        a.question.setPadding(d(6),d(10),d(6),d(10));
        a.question.setTextSize(17);
        Button more=a.button(chat,"",0,this::more);
        face(more,"plus",accent,Look.round(a.tint,d(22)),44);
        more.setContentDescription("Add a file or use your Mac");
        move(a.question,chat);
        for(Button b:new Button[]{a.talk,a.ask}) {
            move(b,chat);b.setText("");
            face(b,b==a.ask?"up":"wave",Color.WHITE,Look.brand(d(22)),44);
        }
        a.ask.setContentDescription("Send");
        a.question.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable text){controls();}
        });
        a.answer.setMinLines(1);
        a.answer.setTextSize(16);
        a.status.setGravity(Gravity.CENTER);
        a.status.setTextSize(13);
        move(a.status,composer);
        LinearLayout pill=column();
        pill.setBackground(pane(30));
        pill.setPadding(d(8),d(4),d(8),d(4));
        LinearLayout.LayoutParams room=new LinearLayout.LayoutParams(-1,-2);room.setMargins(d(2),d(4),d(2),d(8));
        composer.addView(pill,room);composer.setClipToPadding(false);
        pill.addView(chat);
        a.setContentView(page);
        int first=resume;resume=0;
        open(first);
    }
    private TextView hello;
    /** The page to show after the theme changes. */
    private static int resume;
    int d(int n) {return a.dp(n);}
    LinearLayout column() {
        LinearLayout col=new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        return col;
    }
    LinearLayout row() {
        LinearLayout row=new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }
    void move(View v,LinearLayout dest) {
        if(v.getParent()!=null) ((ViewGroup)v.getParent()).removeView(v);
        LinearLayout.LayoutParams p=dest.getOrientation()==LinearLayout.VERTICAL?
            new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1);
        p.setMargins(d(3),d(6),d(3),d(4));
        dest.addView(v,p);
    }
    TextView label(LinearLayout dest,String text,int size,int color,boolean bold) {
        TextView view=new TextView(a);
        view.setText(text);view.setTextSize(size);view.setTextColor(color);
        view.setLineSpacing(0,1.12f);
        if(bold) view.setTypeface(Look.medium());
        move(view,dest);
        return view;
    }
    Look.Glass pane(int radius) {return new Look.Glass(d(radius),a.dark);}
    LinearLayout card(LinearLayout dest) {
        LinearLayout box=column();
        box.setBackground(pane(24));
        box.setPadding(d(16),d(12),d(16),d(14));
        move(box,dest);
        return box;
    }
    /** Makes a card respond to touch. */
    void tap(View v,Runnable action) {
        if(v.getBackground()!=null) v.setBackground(Look.press(v.getBackground(),Look.fade(accent,40)));
        else v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(Look.fade(accent,40)),null,Look.round(Color.WHITE,d(16))));
        v.setOnClickListener(x->action.run());
    }
    /** A round button that shows an icon. */
    void face(View b,String icon,int color,Drawable back,int size) {
        ViewGroup.MarginLayoutParams p=b.getLayoutParams() instanceof LinearLayout.LayoutParams?(LinearLayout.LayoutParams)b.getLayoutParams():new LinearLayout.LayoutParams(0,0);
        LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(d(size),d(size));q.setMarginStart(p.getMarginStart());
        b.setLayoutParams(q);
        b.setMinimumHeight(0);b.setMinimumWidth(0);b.setPadding(0,0,0,0);
        if(b instanceof TextView) {((TextView)b).setMinHeight(0);((TextView)b).setMinWidth(0);}
        b.setBackground(Look.press(back,Look.fade(color,50)));
        b.setForeground(new Icon(icon,color,d(22)));b.setForegroundGravity(Gravity.CENTER);
    }
    void tile(LinearLayout dest,String icon,int color,int size) {
        View v=new View(a);
        v.setBackground(Look.round(Look.fade(color,a.dark?70:30),d(size/3)));
        v.setForeground(new Icon(icon,Look.on(color,a.dark),d(size*5/9)));v.setForegroundGravity(Gravity.CENTER);
        dest.addView(v,new LinearLayout.LayoutParams(d(size),d(size)));
    }
    /** One line of a menu or list: icon, title, optional detail. */
    LinearLayout entry(LinearLayout dest,String icon,int color,String title,String detail,Runnable action) {
        LinearLayout line=row();
        line.setPadding(d(2),d(9),d(2),d(9));line.setMinimumHeight(d(60));
        tile(line,icon,color,40);
        LinearLayout words=column();
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMarginStart(d(14));
        line.addView(words,p);
        TextView name=new TextView(a);
        name.setText(title);name.setTextSize(16);name.setTextColor(ink);name.setTypeface(Look.medium());name.setMaxLines(2);
        words.addView(name);
        if(!detail.isEmpty()) {
            TextView more=new TextView(a);
            more.setText(detail);more.setTextSize(13);more.setTextColor(soft);more.setMaxLines(2);
            words.addView(more);
        }
        dest.addView(line,new LinearLayout.LayoutParams(-1,-2));
        if(action!=null) {
            View arrow=new View(a);
            arrow.setBackground(new Icon("next",soft,d(16)));
            line.addView(arrow,new LinearLayout.LayoutParams(d(16),d(16)));
            tap(line,action);
        }
        return line;
    }
    void title(String text,String detail) {
        TextView name=label(body,text,30,ink,true);
        ((LinearLayout.LayoutParams)name.getLayoutParams()).topMargin=d(10);
        if(!detail.isEmpty()) label(body,detail,15,soft,false);
    }
    void empty(LinearLayout dest,String icon,String text) {
        LinearLayout box=column();
        box.setGravity(Gravity.CENTER_HORIZONTAL);box.setPadding(d(20),d(24),d(20),d(24));
        tile(box,icon,Look.TEAL,56);
        label(box,text,15,soft,false).setGravity(Gravity.CENTER);
        dest.addView(box,new LinearLayout.LayoutParams(-1,-2));
    }
    void mic() {
        boolean on=Listener.running;
        face(a.wake,on?"mic":"micoff",on?accent:soft,on?Look.round(a.tint,d(22)):pane(22),44);
    }
    /** Shows moving dots after the user's message until the answer arrives. */
    void waiting() {
        View old=turns.findViewWithTag("dots");
        List<Chat.Turn> all=Chat.all();
        boolean show=(a.busy||Listener.conversing&&Listener.state.startsWith("Thinking"))&&!all.isEmpty()&&all.get(all.size()-1).user;
        if(show==(old!=null)) return;
        if(!show) {turns.removeView(old);return;}
        View dots=new Look.Dots(a,accent);dots.setTag("dots");
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(d(64),d(36));p.setMargins(d(36),d(6),0,d(6));
        turns.addView(dots,p);
        scroll.post(()->scroll.smoothScrollTo(0,body.getHeight()));
    }
    void open(int index) {
        if(index!=0&&page.getWindowToken()!=null) {
            a.question.clearFocus();
            a.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(page.getWindowToken(),0);
        }
        selected=index;
        agent.leave();
        composer.setVisibility(index==0?View.VISIBLE:View.GONE);
        fresh.setVisibility(index==0?View.VISIBLE:View.GONE);
        shownRevision=-1;shownLast="";
        for(int i=0;i<tabs.length;i++) {
            if(tabs[i]==null) continue;
            tabs[i].setTextColor(i==index?accent:soft);
            tabs[i].setSelected(i==index);
            String shape=i==0?"chat":i==6?"grid":i==4?"check":i==5?"spark":"people";
            Drawable icon=new Icon(shape,i==index?accent:soft,d(22));
            LayerDrawable face=new LayerDrawable(new Drawable[]{Look.round(i==index?a.tint:Color.TRANSPARENT,d(14)),icon});
            face.setLayerSize(0,d(52),d(28));face.setLayerSize(1,d(22),d(22));face.setLayerGravity(1,Gravity.CENTER);
            face.setBounds(0,0,d(52),d(28));
            tabs[i].setCompoundDrawables(null,face,null,null);
        }
        body.removeAllViews();
        if(index==0) {
            move(hero,body);
            // Large text needs its full height, so the page scrolls instead of cutting the logo.
            boolean big=a.getResources().getConfiguration().fontScale>1.1f;
            hero.setLayoutParams(big?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(-1,0,1));
            hero.setMinimumHeight(big?0:d(480));
            move(turns,body);
        } else if(index==4) {
            title("Tasks",LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")));
            move(today,body);
            LinearLayout links=card(body);
            entry(links,"calendar",Look.BLUE,"Mail & calendar","Today’s events and follow-ups",this::followups);
            entry(links,"chart",Look.VIOLET,"Last 60 days","What you finished, day by day",()->open(2));
        } else if(index==1) meetings();
        else if(index==2) history();
        else if(index==5) agent.open();
        else if(index==6) board.open();
        else settings();
        refresh();
        if(index!=0||Chat.all().isEmpty()) scroll.post(()->scroll.scrollTo(0,0));
        if(android.animation.ValueAnimator.areAnimatorsEnabled()) {
            body.setAlpha(0);body.setTranslationY(d(10));
            body.animate().alpha(1).translationY(0).setDuration(180).start();
        }
    }
    void refresh() {
        if(selected==1 && meeting!=null) {
            meeting.setText(Meeting.active?"Finish recording":Meeting.processing?"Writing notes…":"Record meeting");
            meeting.setEnabled(!Meeting.processing);
            pause.setVisibility(Meeting.active?View.VISIBLE:View.GONE);
            drop.setVisibility(Meeting.active?View.VISIBLE:View.GONE);
            pause.setText(Meeting.paused?"Resume":"Pause");
        }
        String mode=a.memory.store.getString("mode","fast");
        model.setText((Chat.hidden&&selected==0?"Private":mode.equals("agent")?"Agent":mode.equals("smart")?"Thinking":"Instant"));
        model.setContentDescription("Choose how Dobby answers");
        controls();
        mic();
        if(selected==0) {conversation();waiting();}
        if(selected!=4) return;
        today.removeAllViews();
        Journal journal=new Journal(a.memory);
        int open=0,late=0;
        for(Memory.Entry e:journal.entries) if(!e.done && e.due>0) {
            if(e.due<System.currentTimeMillis()) late++;
            open++;
        }
        LinearLayout metrics=row();
        today.addView(metrics);
        int[] counts={open,journal.finished[0],late};
        String[] kinds={"Open","Done today","Late"};
        int[] shades={Look.TEAL,Look.BLUE,late>0?Look.CORAL:Look.AMBER};
        for(int i=0;i<3;i++) {
            LinearLayout box=card(metrics);
            label(box,String.valueOf(counts[i]),28,Look.on(shades[i],a.dark),true);
            label(box,kinds[i],13,soft,false);
        }
        LinearLayout box=card(today);
        if(open==0) empty(box,"check","Nothing to do. Add a task, or just tell Dobby what you need to remember.");
        int shown=0;
        for(Memory.Entry e:journal.entries) if(!e.done && e.due>0 && shown++<20) {
            CheckBox check=new CheckBox(a);
            boolean over=e.due<System.currentTimeMillis();
            String task=Memory.tidy(e.text);
            android.text.SpannableString words=new android.text.SpannableString(task+"\n"+(over?"Late · ":"")+e.label());
            words.setSpan(new android.text.style.ForegroundColorSpan(over?Look.on(Look.CORAL,a.dark):soft),task.length(),words.length(),0);
            words.setSpan(new android.text.style.RelativeSizeSpan(.84f),task.length(),words.length(),0);
            check.setText(words);check.setTextSize(16);check.setTextColor(ink);check.setMinHeight(d(58));
            tick(check);
            check.setOnClickListener(v->a.memory.finish(e.id,false));
            move(check,box);
        }
        move(a.summary,box);
        TextView review=label(box,"See daily review  →",15,accent,true);
        review.setMinHeight(d(40));
        review.setGravity(Gravity.CENTER_VERTICAL);
        review.setOnClickListener(v->detail("Daily review",journal.summary(0)));
    }
    /** One button beside the message box: Send while typing, otherwise Talk or End. */
    void controls() {
        boolean typing=a.question.getText().toString().trim().length()>0;
        a.ask.setVisibility(typing?View.VISIBLE:View.GONE);
        a.talk.setVisibility(typing?View.GONE:View.VISIBLE);
        boolean live=Listener.conversing;
        a.talk.setContentDescription(live?"End":"Talk");
        face(a.talk,live?"stop":"wave",Color.WHITE,live?Look.round(0xffc9503f,d(22)):Look.brand(d(22)),44);
        a.talk.setEnabled(Listener.conversing || !a.busy);
    }
    /** Round check marks instead of square boxes. */
    void tick(CheckBox box) {
        StateListDrawable mark=new StateListDrawable();
        mark.addState(new int[]{android.R.attr.state_checked},new Icon("check",accent,d(26)));
        mark.addState(new int[]{},new Icon("ring",soft,d(26)));
        box.setButtonTintList(null);box.setButtonDrawable(mark);
        box.setPadding(d(12),0,0,0);
    }
    void progress(LinearLayout dest,int done,int all) {
        LinearLayout track=row();
        track.setBackground(Look.round(a.tint,d(4)));
        View fill=new View(a);
        fill.setBackground(Look.brand(d(4)));
        track.addView(fill,new LinearLayout.LayoutParams(0,-1,done));
        track.addView(new View(a),new LinearLayout.LayoutParams(0,-1,Math.max(0,all-done)));
        track.setContentDescription(done+" of "+all+" done");
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,d(8));p.setMargins(d(3),d(4),d(3),d(8));
        dest.addView(track,p);
    }
    void more() {
        Panel p=new Panel(this,"Add to chat");
        LinearLayout box=card(p.list);
        entry(box,"camera",Look.CORAL,"Take a photo","Ask about what’s in front of you",()->{p.dismiss();a.camera();});
        entry(box,"image",Look.VIOLET,"Choose a photo","Answered on this phone",()->{p.dismiss();pickFile("image/*",13);});
        entry(box,"file",Look.BLUE,"Give Dobby a file to work with","Copied to your Mac project",()->{p.dismiss();pickFile("*/*",10);});
        entry(box,"search",Look.AMBER,"Review a file now","A quick check on your Mac",()->{p.dismiss();pickFile("*/*",6);});
        entry(box,"laptop",Look.TEAL,"Ask my Mac the question I typed","Uses the model on your Mac",()->{p.dismiss();a.mac(null);});
        p.show();
    }
    private void pickFile(String type,int code) {
        a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE),code);
    }
    void conversation() {
        int revision=Chat.revision;
        if(revision==shownRevision) return;
        shownRevision=revision;
        List<Chat.Turn> all=Chat.all();
        hero.setVisibility(all.isEmpty()?View.VISIBLE:View.GONE);
        turns.removeAllViews();
        for(Chat.Turn t:all) {
            if(t.job!=null) {work(t.job);continue;}
            LinearLayout line=row();
            line.setGravity(t.user?Gravity.END:Gravity.START);
            turns.addView(line);
            TextView bubble=new TextView(a);
            bubble.setText(t.text);bubble.setTextSize(17);bubble.setTextIsSelectable(true);
            bubble.setTextColor(t.user?Color.WHITE:ink);
            bubble.setMaxWidth(d(300));
            bubble.setPadding(d(14),d(10),d(14),d(10));
            GradientDrawable shape=Look.brand(d(22));
            float r=d(22),s=d(6);
            shape.setCornerRadii(new float[]{r,r,r,r,s,s,r,r});
            bubble.setLineSpacing(0,1.15f);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);
            p.setMargins(d(3),d(8),d(3),d(6));
            if(t.user) {bubble.setBackground(shape);bubble.setPadding(d(16),d(11),d(16),d(11));}
            else avatar(line);
            line.addView(bubble,p);
            if(!t.user) {
                bubble.setMaxWidth(Integer.MAX_VALUE);
                bubble.setPadding(d(10),d(3),d(4),d(2));
                p.width=0;p.weight=1;
                if(t.action!=null) {
                    int first=0xff08695f;
                    for(Handoff h:t.action.choices(a.memory.store.getString("favourite."+t.action.kind,""))) {
                        Button go=a.button(turns,h.label,first,()->{h.kind=t.action.kind;a.act(h);});
                        first=0;
                        LinearLayout.LayoutParams where=new LinearLayout.LayoutParams(-2,d(48));where.setMargins(d(41),d(4),0,d(6));go.setLayoutParams(where);go.setPadding(d(24),0,d(24),0);
                    }
                } else {
                    LinearLayout tools=row();tools.setPadding(d(34),0,0,d(4));turns.addView(tools);
                    tool(tools,"Copy",()->{a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Dobby",t.text));Toast.makeText(a,"Copied",Toast.LENGTH_SHORT).show();});
                    tool(tools,"Listen",()->{if(!a.busy) a.run("Speaking…",()->a.assistant.speak(t.text,a.male.isChecked()?1:0));});
                    tool(tools,"Share",()->a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,t.text),"Share")));
                }
            }
        }
        // Keep the newest message, or the Approve button, in view.
        Work.Job job=all.isEmpty()?null:all.get(all.size()-1).job;
        String last=all.size()+(job==null?"":job.view());
        if(!last.equals(shownLast)) scroll.post(()->scroll.smoothScrollTo(0,body.getHeight()));
        shownLast=last;
    }
    /** A task in the conversation: progress, anything to approve, and the result. */
    void work(Work.Job job) {
        LinearLayout box=card(turns);
        LinearLayout top=row();box.addView(top);
        tile(top,job.status.equals("done")?"check":"spark",job.status.equals("waiting")?Look.AMBER:Look.TEAL,32);
        TextView state=label(top,Agent.state(job.status),16,ink,true);
        ((LinearLayout.LayoutParams)state.getLayoutParams()).setMarginStart(d(10));
        for(String step:job.steps) label(box,step,15,soft,false);
        if(!job.ask.isEmpty()) {
            TextView ask=label(box,job.ask.length()>1500?job.ask.substring(0,1500)+"…":job.ask,16,ink,false);
            ask.setTextIsSelectable(true);
            LinearLayout answer=row();box.addView(answer);
            move(a.button(answer,"Approve",0xff08695f,()->Work.decide(a.getApplicationContext(),job,true)),answer);
            move(a.button(answer,"Decline",0,()->Work.decide(a.getApplicationContext(),job,false)),answer);
        }
        if(!job.answer.isEmpty()) label(box,job.answer,17,ink,false).setTextIsSelectable(true);
        for(String path:job.saved) a.button(box,"Open "+path,0,()->agent.view(job.project,path));
        if(job.open()) {
            TextView stop=label(box,"Stop task",14,accent,true);
            stop.setMinHeight(d(48));stop.setGravity(Gravity.CENTER_VERTICAL);
            stop.setOnClickListener(v->Work.stop(a.getApplicationContext(),job));
        }
    }
    private void tool(LinearLayout line,String name,Runnable action) {
        View v=new View(a);
        v.setForeground(new Icon(name.equals("Copy")?"copy":name.equals("Listen")?"speaker":"share",soft,d(18)));v.setForegroundGravity(Gravity.CENTER);
        v.setContentDescription(name);
        tap(v,action);
        line.addView(v,new LinearLayout.LayoutParams(d(44),d(40)));
    }
    private void avatar(LinearLayout line) {
        ImageView face=new ImageView(a);
        face.setImageBitmap(Mark.bitmap(d(30),a.dark));
        line.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(d(28),d(28));p.setMargins(d(2),d(8),0,0);
        line.addView(face,p);
    }
    interface Typed {void accept(String text);}
    void prompt(String title,String initial,Typed done) {
        EditText field=new EditText(a);
        field.setText(initial);field.setSelection(initial.length());field.setSingleLine(true);
        LinearLayout box=column();box.setPadding(d(20),d(8),d(20),0);box.addView(field);
        AlertDialog dialog=new Look.Ask(a).setTitle(title).setView(box).setNegativeButton("Cancel",null)
            .setPositiveButton("OK",(x,k)->{String text=field.getText().toString().trim();if(!text.isEmpty()) done.accept(text);}).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.show();field.requestFocus();
    }
    void models() {
        String[][] rows={{"fast","bolt","Instant","Quick answers on this phone"},{"smart","spark","Thinking","Better answers, slower, on this phone"},{"agent","laptop","Agent","Multi-step work on your Mac"}};
        int[] shades={Look.AMBER,Look.VIOLET,Look.TEAL};
        String now=a.memory.store.getString("mode","fast");
        Panel p=new Panel(this,"How should Dobby answer?");
        LinearLayout box=card(p.list);
        for(int i=0;i<3;i++) {
            String key=rows[i][0];
            LinearLayout line=entry(box,rows[i][1],shades[i],rows[i][2]+(key.equals(now)?"  ·  selected":""),rows[i][3],()->{a.mode(key);p.dismiss();});
            line.setSelected(key.equals(now));
        }
        p.show();
    }
    void papers() {
        Panel p=new Panel(this,"Documents");
        List<Papers.Paper> all=Papers.all(a);
        LinearLayout box=card(p.list);
        if(all.isEmpty()) empty(box,"file","Try “Research solar panels” or “Write a letter about a late delivery”.");
        for(Papers.Paper x:all) entry(box,x.title.startsWith("Research")?"search":"file",x.title.startsWith("Research")?Look.BLUE:Look.TEAL,x.title,
            Instant.ofEpochMilli(x.at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM · h:mm a")),()->{p.dismiss();paper(x.id);});
        p.show();
    }
    private String copy="";
    void paper(String id) {
        Papers.Paper x=Papers.load(a,id);
        if(x==null) {detail("Document","This document was deleted.");return;}
        Panel p=new Panel(this,x.title);
        p.note(x.text);
        LinearLayout line=row();p.list.addView(line);
        chip(line,"Share",true,()->a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT,x.title).putExtra(Intent.EXTRA_TEXT,x.text),"Share")));
        chip(line,"Save a copy",false,()->{copy=x.title+"\n\n"+x.text;a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/plain").addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(Intent.EXTRA_TITLE,x.title.replaceAll("[^\\p{L}\\p{N} -]","").trim()+".txt"),15);});
        p.action("Delete",0xff49333c,()->p.confirm("Delete this document?",x.title,()->{Papers.delete(a,id);Toast.makeText(a,"Deleted",Toast.LENGTH_SHORT).show();}));
        p.show();
    }
    void saveCopy(android.net.Uri to) {
        try(java.io.OutputStream out=a.getContentResolver().openOutputStream(to,"wt")) {
            out.write(copy.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Toast.makeText(a,"Saved",Toast.LENGTH_SHORT).show();
        } catch(java.io.IOException | RuntimeException e) {detail("Document","The copy could not be saved.");}
    }
    /** Past chats and the places that are not in the bottom bar. */
    void drawer() {drawer("");}
    private void drawer(String words) {
        Panel p=new Panel(this,"Chats");
        LinearLayout top=row();p.list.addView(top);
        chip(top,"New chat",true,()->{p.dismiss();a.newChat();});
        chip(top,"Private chat",false,()->{p.dismiss();a.newChat();Chat.secret();refresh();Toast.makeText(a,"This chat won’t be saved",Toast.LENGTH_SHORT).show();});
        LinearLayout places=card(p.list);
        entry(places,"search",Look.BLUE,"Search","Find words in your chats",()->prompt("Search chats",words,text->{p.dismiss();drawer(text);}));
        entry(places,"file",Look.TEAL,"Documents","Research and drafts made on this phone",()->{p.dismiss();papers();});
        entry(places,"clock",Look.AMBER,"Activity","Coming up, and what Dobby did",()->{p.dismiss();activity();});
        entry(places,"sliders",Look.VIOLET,"Settings","Voice, privacy, internet and more",()->{p.dismiss();open(3);});
        List<Chats.Info> found=Chats.find(words);
        if(!words.isEmpty()) label(p.list,found.size()+" with “"+words+"”",14,soft,true);
        else label(p.list,found.isEmpty()?"Your chats will appear here.":"Recent",15,soft,true);
        int shown=0;
        for(Chats.Info i:found) {
            if(shown++==40) {label(p.list,"Search to find older chats.",14,soft,false);break;}
            LinearLayout line=row();p.list.addView(line);
            TextView name=label(line,i.title+"\n"+Instant.ofEpochMilli(i.updated).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM · h:mm a")),15,i.id.equals(Chat.id)?accent:ink,false);
            name.setMinHeight(d(50));name.setGravity(Gravity.CENTER_VERTICAL);
            name.setOnClickListener(v->{p.dismiss();a.newChat();Chat.open(i.id);open(0);scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));});
            View more=new View(a);line.addView(more);
            face(more,"more",soft,Look.round(Color.TRANSPARENT,d(22)),44);
            more.setContentDescription("Options for "+i.title);
            more.setOnClickListener(v->new Look.Ask(a).setTitle(i.title).setItems(new String[]{"Rename","Delete"},(x,k)->{
                if(k==0) prompt("Rename chat",i.title,text->{Chats.rename(i.id,text);p.dismiss();drawer(words);});
                else new Look.Ask(a).setMessage("Delete this chat? This can’t be undone.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(y,z)->{
                    if(i.id.equals(Chat.id)) a.newChat();
                    Chats.delete(i.id);Archive.update(a);p.dismiss();drawer(words);
                }).show();
            }).show());
        }
        p.show();
    }
    void activity() {
        Panel p=new Panel(this,"Activity");
        label(p.list,"Coming up",17,ink,true);
        int n=0;
        for(Memory.Entry e:a.memory.all()) if(!e.done && e.due>System.currentTimeMillis() && n++<8) label(p.list,Memory.tidy(e.text)+"\n"+e.label(),15,ink,false);
        if(n==0) label(p.list,"Nothing scheduled.",15,soft,false);
        label(p.list,"What Dobby did",17,ink,true);
        List<String> done=Trail.recent(a);
        for(String line:done.subList(0,Math.min(60,done.size()))) label(p.list,line,15,ink,false);
        if(done.isEmpty()) label(p.list,"Nothing recorded yet.",15,soft,false);
        else a.button(p.list,"Clear activity",0xff49333c,()->{Trail.clear(a);p.dismiss();activity();});
        p.show();
    }
    static View detach(View v) {
        if(v.getParent()!=null) ((ViewGroup)v.getParent()).removeView(v);
        return v;
    }
    void detail(String title,String text) {
        Panel p=new Panel(this,title);
        p.note(text);
        p.show();
    }
    void followups() {
        LinearLayout list=column();
        list.setPadding(d(16),d(12),d(16),d(18));
        ScrollView panel=new ScrollView(a);
        panel.addView(list);
        AlertDialog popup=new Look.Ask(a).setTitle("Follow-ups").setView(panel)
            .setNegativeButton("Close",null).create();
        int mails=0;
        for(Memory.Entry e:a.memory.all()) if(e.due==0 && e.text.startsWith("Mail · ")) {
            label(list,e.text,15,ink,false);
            a.button(list,"Create task",0xff08695f,()->{
                popup.dismiss();
                a.entries("Review "+e.text.substring(7));
            });
            mails++;
        }
        if(mails==0) label(list,"No email previews. Enable Gmail previews in Settings to capture new notifications.",14,soft,false);
        if(a.checkSelfPermission(android.Manifest.permission.READ_CALENDAR)!=0) {
            label(list,"Connect your calendar in Settings to see today’s meetings.",14,soft,false);
        } else {
            ZoneId zone=ZoneId.systemDefault();
            LocalDate today=LocalDate.now();
            long from=today.atStartOfDay(zone).toInstant().toEpochMilli();
            long to=today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
            String[] columns={"event_id","title","begin","end","allDay"};
            label(list,"Today’s events",17,accent,true);
            try(android.database.Cursor events=android.provider.CalendarContract.Instances.query(
                    a.getContentResolver(),columns,from,to)) {
                while(events!=null && events.moveToNext()) {
                    if(events.getInt(4)!=0) continue;
                    String key="attendance."+events.getLong(0)+"."+events.getLong(2);
                    String title=events.getString(1);
                    String time=Instant.ofEpochMilli(events.getLong(2)).atZone(zone).format(DateTimeFormatter.ofPattern("h:mm a"));
                    label(list,time+" · "+title,15,ink,false);
                    if(events.getLong(3)>System.currentTimeMillis()) continue;
                    if(a.memory.store.contains(key)) {
                        label(list,a.memory.store.getString(key,""),14,accent,false);
                        continue;
                    }
                    a.button(list,"Attended",0xff25475f,()->{
                        a.memory.store.edit().putString(key,"Attended").apply();
                        popup.dismiss();followups();
                    });
                    a.button(list,"Missed · plan follow-up",0xff25475f,()->{
                        a.memory.store.edit().putString(key,"Missed").apply();
                        popup.dismiss();a.entries("Follow up on "+title);
                    });
                }
            }
        }
        popup.show();
    }
    int offset,filter,pageIndex,revision;
    final String[] groups={"Listening & privacy","Voice & model","Mail & calendar","Mac & BrightERP","Backup & export","Personality & suggestions","Internet & location","Apps & notifications","About you & memory","Chat history","Alerts & checks"};
    void settings(){
        title("Settings","");
        String[] details={"Teach Dobby your voice, highlights, task capture","Language, speaking speed and preview","Gmail previews and calendar access","USB connection and data import","365 days of activity","Style, daily check-ins and quiet hours","What Dobby can use online","Open apps, read and answer messages","Your name, details and saved notes","Save, clear or keep chats private","Missed messages, events, late tasks and clashes"};
        String[] icons={"mic","speaker","mail","laptop","box","face","globe","grid","person","chat","clock"};
        int[] shades={Look.TEAL,Look.BLUE,Look.CORAL,Look.VIOLET,Look.AMBER,Look.CORAL,Look.BLUE,Look.VIOLET,Look.AMBER,Look.TEAL,Look.BLUE};
        section("Personal",new int[]{8,10,5,1},icons,shades,details);
        appearance();
        section("Privacy and access",new int[]{0,9,7,6},icons,shades,details);
        section("Connections and data",new int[]{2,3,4},icons,shades,details);
        String version="";
        try {version=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;} catch(android.content.pm.PackageManager.NameNotFoundException e) {}
        label(body,"Dobby "+version,13,soft,false).setGravity(Gravity.CENTER);
    }
    private void section(String name,int[] items,String[] icons,int[] shades,String[] details) {
        label(body,name,14,soft,true);
        LinearLayout box=card(body);
        for(int i:items) {int index=i;entry(box,icons[i],shades[i],groups[i],details[i],()->panel(index));}
    }
    private void appearance() {
        android.content.SharedPreferences store=a.memory.store;
        label(body,"Appearance",14,soft,true);
        LinearLayout theme=card(body);
        label(theme,"Theme",16,ink,true);
        LinearLayout choices=row();theme.addView(choices);
        String now=store.getString("theme",store.getBoolean("dark",false)?"dark":"light");
        String[][] themes={{"light","Light"},{"dark","Dark"},{"auto","Automatic"}};
        for(String[] t:themes) {
            boolean on=t[0].equals(now);
            chip(choices,t[1],on,()->{if(!on) {store.edit().putString("theme",t[0]).commit();reload();}}).setSelected(on);
        }
        label(theme,"Automatic follows your phone’s light or dark setting.",13,soft,false);
        label(theme,"Text size",16,ink,true);
        pick(theme,new String[]{"Normal","Large","Larger"},"textSize",0,this::reload);
    }
    private void reload() {resume=3;a.recreate();}
    /** A row of choices saved as a number. */
    private void pick(LinearLayout box,String[] names,String key,int usual,Runnable after) {
        LinearLayout line=row();box.addView(line);
        int now=a.memory.store.getInt(key,usual);
        for(int i=0;i<names.length;i++) {
            int k=i;
            chip(line,names[i],i==now,()->{if(k!=now) {a.memory.store.edit().putInt(key,k).commit();after.run();}}).setSelected(i==now);
        }
    }
    private void alerts(LinearLayout box) {
        android.content.SharedPreferences store=a.memory.store;
        label(box,"Tell me about",15,accent,true);
        String[] names={"Events starting in 15 minutes","Messages and missed calls I haven’t opened","Tasks that are late"};
        String[] notes={"Uses your calendar on this phone.","Looks every half hour at notifications still waiting. A message counts after 2 hours, a missed call after 30 minutes. Dobby shows who it is from, never the message, and skips groups.","One summary a day, after 10 am, in place of a repeat for each task."};
        for(int i=0;i<3;i++) {
            String key=Watch.KINDS[i];
            int k=i;
            Switch s=a.add(box,new Switch(a),names[i],15);
            s.setChecked(store.getBoolean(key,false));
            s.setOnCheckedChangeListener((v,on)->{
                if(on&&!a.ensureNotifications(5)) {v.setChecked(false);return;}
                if(on&&k==0&&a.checkSelfPermission(android.Manifest.permission.READ_CALENDAR)!=0) {a.requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR},16);return;}
                store.edit().putBoolean(key,on).apply();
                Watch.schedule(a);
                if(on&&k==1&&Inbox.live==null) {
                    detail("One more step","Switch on Dobby in the list that opens next.");
                    a.startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                }
            });
            label(box,notes[i],14,soft,false);
        }
        label(box,"No more than "+Watch.LIMIT+" message and task alerts a day. All alerts stop during quiet hours, 10 pm to 7 am, if those are on. Android may delay a check while the phone sleeps.",14,soft,false);
        label(box,"In conversation",15,accent,true);
        Switch checks=a.add(box,new Switch(a),"Point out clashes and wrong dates",15);
        checks.setChecked(store.getBoolean("checks",true));
        checks.setOnCheckedChangeListener((v,on)->store.edit().putBoolean("checks",on).apply());
        label(box,"For example, two meetings at the same time, or a weekday that doesn’t match the date. Only when you are talking to Dobby. You can also ask “What did I miss?”",14,soft,false);
    }
    private void you(LinearLayout box) {
        android.content.SharedPreferences store=a.memory.store;
        String[] keys={"name","about"},titles={"What should Dobby call you?","What should Dobby know about you?"},hints={"Your name","For example: I’m vegetarian and I run a small shop"};
        EditText[] fields=new EditText[2];
        for(int i=0;i<2;i++) {
            label(box,titles[i],15,accent,true);
            EditText e=fields[i]=a.add(box,new EditText(a),"",16);
            e.setText(store.getString(keys[i],""));e.setHint(hints[i]);
            e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(i==0?40:400)});
            e.setBackground(Look.round(a.tint,d(16)));e.setPadding(d(14),d(10),d(14),d(10));
            e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|(i==0?android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS:android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE));
            e.setMaxLines(i==0?1:5);
        }
        a.button(box,"Save",0xff08695f,()->{
            store.edit().putString("name",fields[0].getText().toString().trim()).putString("about",fields[1].getText().toString().trim()).apply();
            a.assistant.load(store);
            a.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(box.getWindowToken(),0);
            String text=hello.getText().toString().replaceFirst(",.*",""),name=store.getString("name","");
            hello.setText(name.isEmpty()?text:text+", "+name);
            Toast.makeText(a,"Saved",Toast.LENGTH_SHORT).show();
        });
        label(box,"Kept on this phone and used for answers made on it. Do not enter passwords or bank details.",14,soft,false);
        Switch learn=a.add(box,new Switch(a),"Learn about me from chats",15);
        learn.setChecked(store.getBoolean("learn",true));
        learn.setOnCheckedChangeListener((v,on)->store.edit().putBoolean("learn",on).apply());
        label(box,"When you say something like “I’m vegetarian”, Dobby keeps it and tells you. It never learns from private chats, and skips anything that looks like a password or ID number.",14,soft,false);
        List<String> facts=Facts.all(store);
        for(String fact:facts) {
            LinearLayout line=row();box.addView(line);
            label(line,fact,15,ink,false);
            View gone=new View(a);line.addView(gone);
            face(gone,"trash",soft,Look.round(Color.TRANSPARENT,d(22)),44);
            gone.setContentDescription("Forget "+fact);
            gone.setOnClickListener(v->{List<String> left=Facts.all(store);left.remove(fact);Facts.save(store,left);Archive.update(a);panel(8);});
        }
        if(facts.size()>1) a.button(box,"Forget all of these",0xff49333c,()->new Look.Ask(a).setTitle("Forget everything learned?").setMessage("Your name and details above stay. This can’t be undone.")
            .setNegativeButton("Cancel",null).setPositiveButton("Forget",(x,k)->{Facts.save(store,new ArrayList<>());Archive.update(a);panel(8);}).show());
        Switch notes=a.add(box,new Switch(a),"Use my saved notes in answers",15);
        notes.setChecked(store.getBoolean("useNotes",true));
        notes.setOnCheckedChangeListener((v,on)->store.edit().putBoolean("useNotes",on).apply());
        a.button(box,"See or delete tasks and notes",0,()->a.entries());
    }
    private void chats(LinearLayout box) {
        int count=Chats.files().length;
        label(box,count==0?"No saved chats":count==1?"1 saved chat":count+" saved chats",16,ink,true);
        Switch keep=a.add(box,new Switch(a),"Save new chats",15);
        keep.setChecked(Chats.saving);
        keep.setOnCheckedChangeListener((v,on)->{Chats.saving=on;a.memory.store.edit().putBoolean("saveChats",on).apply();});
        label(box,"When this is off, new messages disappear when you start another chat or Dobby closes. Chats you already saved stay until you delete them.",14,soft,false);
        if(count>0) a.button(box,"Delete all chats",0xff49333c,()->new Look.Ask(a).setTitle("Delete all chats?")
            .setMessage("This removes every saved chat from this phone and its backup copy. Tasks, notes and recordings stay. This can’t be undone.")
            .setNegativeButton("Cancel",null).setPositiveButton("Delete all",(x,k)->{
                a.newChat();Chats.deleteAll();Archive.update(a);open(3);panel(9);
            }).show());
    }
    Drawable turned() {
        return new Icon("prev",accent,d(18));
    }
    void panel(int index){
        body.removeAllViews();
        TextView back=label(body,"Settings",16,accent,true);
        back.setCompoundDrawablesRelativeWithIntrinsicBounds(turned(),null,null,null);back.setCompoundDrawablePadding(d(6));
        back.setMinHeight(d(48));back.setGravity(Gravity.CENTER_VERTICAL);
        back.setOnClickListener(v->open(3));
        LinearLayout box=card(body);
        label(box,groups[index],22,ink,true);
        preferences.getChildAt(0).setVisibility(View.GONE);
        for(int i=1;i<preferences.getChildCount();i++){
            View control=preferences.getChildAt(i);
            int section=i<=2?0:i<=7?1:i<=9?3:i<=11?1:2;
            control.setVisibility(section==index?View.VISIBLE:View.GONE);
        }
        preferences.setPadding(0,0,0,0);
        move(preferences,box);
        if(index==0){
            Train.settings(this,box);
            Switch save=a.add(box,new Switch(a),"Keep important highlights",15);
            save.setChecked(a.memory.store.getBoolean("voiceLog",false));
            save.setOnCheckedChangeListener((v,on)->a.memory.store.edit().putBoolean("voiceLog",on).apply());
            label(box,"While listening, Dobby checks nearby speech on this phone. Only selected text is kept. It can miss details or misclassify speech. Manual recordings include audio.",14,soft,false);
        }
        if(index==1) {
            label(box,"Speaking speed",15,accent,true);
            pick(box,new String[]{"Slow","Normal","Fast"},"rate",1,()->{a.assistant.load(a.memory.store);panel(1);});
        }
        if(index==8) you(box);
        if(index==9) chats(box);
        if(index==10) alerts(box);
        if(index==5) {
            label(box,"Personality",15,accent,true);
            for(int from=0;from<4;from+=2) {
                LinearLayout line=row();box.addView(line);
                for(int i=from;i<from+2;i++) {int k=i;chip(line,Assistant.STYLE_NAMES[i],a.assistant.style==i,()->{a.assistant.style=k;a.memory.store.edit().putInt("style",k).apply();panel(5);});}
            }
            label(box,"Daily briefing",15,accent,true);
            for(int i=0;i<Nudges.CHOICES.length;i++) {int k=i;chip(box,Nudges.CHOICES[i],a.memory.store.getInt("nudges",0)==i,()->{
                a.memory.store.edit().putInt("nudges",k).apply();Nudges.schedule(a);if(k>0) a.ensureNotifications(5);panel(5);});}
            label(box,"Weather, calendar, tasks and how many notifications are waiting. You can also say “Brief me”.",14,soft,false);
            EditText city=a.add(box,new EditText(a),"",16);
            city.setText(a.memory.store.getString("city",""));city.setHint("City for weather, such as Chennai");city.setSingleLine(true);
            city.setBackground(Look.round(a.tint,d(16)));city.setPadding(d(14),d(10),d(14),d(10));
            city.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(60)});
            Runnable keep=()->a.memory.store.edit().putString("city",city.getText().toString().trim()).apply();
            city.setOnFocusChangeListener((v,on)->{if(!on) keep.run();});
            a.button(box,"Save and show a briefing now",0,()->{
                keep.run();
                if(!a.getSystemService(android.app.NotificationManager.class).areNotificationsEnabled()) {a.ensureNotifications(5);return;}
                android.content.Context app=a.getApplicationContext();
                new Thread(()->Nudges.post(app)).start();
                Toast.makeText(a,"Look in your notifications",Toast.LENGTH_SHORT).show();
            });
            Switch hours=a.add(box,new Switch(a),"Quiet hours, 10 pm to 7 am",15);
            hours.setChecked(a.memory.store.getBoolean("quietHours",true));
            hours.setOnCheckedChangeListener((v,on)->a.memory.store.edit().putBoolean("quietHours",on).apply());
            label(box,"Quiet hours hold back suggestions and work updates. Reminders you set still arrive on time.",14,soft,false);
        }
        if(index==6) {
            Switch online=a.add(box,new Switch(a),"Use the internet",15);
            online.setChecked(a.memory.store.getBoolean("online",false));
            online.setOnCheckedChangeListener((v,on)->a.memory.store.edit().putBoolean("online",on).apply());
            label(box,"For weather (Open-Meteo), facts (Wikipedia), headlines (BBC), exchange rates (Frankfurter) and pages you ask Dobby to read. Each service receives your search words and internet address. Your chats, tasks and recordings are not sent.",14,soft,false);
            boolean here=a.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)==0;
            label(box,"Approximate location: "+(here?"allowed while Dobby is open":"off"),15,accent,true);
            label(box,"Used only when you ask about weather or where you are. For weather it is rounded to about 10 km.",14,soft,false);
            a.button(box,here?"Change in Android settings":"Allow approximate location",0,()->{
                if(here) a.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.fromParts("package",a.getPackageName(),null)));
                else a.requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION},14);
            });
        }
        if(index==7) {
            label(box,"Dobby can open any of the "+Apps.installed(a).size()+" apps on this phone. Say “open” and the app’s name.",15,ink,false);
            Switch read=a.add(box,new Switch(a),"Read notifications when I ask",15);
            read.setChecked(a.memory.store.getBoolean("notices",false));
            read.setOnCheckedChangeListener((v,on)->a.memory.store.edit().putBoolean("notices",on).apply());
            label(box,"Only notifications waiting on the phone right now, and only when you ask. What Dobby reads out stays in that chat; a private chat is not saved. Codes and passwords are skipped. Replies are sent after you tap Send reply.",14,soft,false);
            label(box,Inbox.live!=null?"Android notification access: on":"Android notification access: off",15,accent,true);
            a.button(box,"Android notification settings",0,()->a.startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
            label(box,"Dobby cannot see or control what happens inside other apps.",14,soft,false);
        }
        if(index==3)a.button(box,"Check USB connection",0xff25475f,()->a.mac(android.net.Uri.EMPTY));
        if(index==4){
            File archive=Archive.file(a);
            label(box,a.memory.store.getBoolean("backupError",false)?"Backup failed · check storage":archive.isFile()?"Updated "+Instant.ofEpochMilli(archive.lastModified()).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM · h:mm a")):"Preparing backup…",15,accent,true);
            label(box,"Private copy on this phone. Includes up to 365 days of dated tasks, notes, mail previews and new discussion text. Excludes raw audio and older unclassified clips. Deletions also update this copy.",15,ink,false);
            label(box,"Export to keep a separate copy. The ZIP is unencrypted. Choose a private folder.",14,soft,false);
            a.button(box,"Export ZIP",0xff08695f,()->a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"Dobby-"+LocalDate.now()+".zip"),9));
        }
        scroll.scrollTo(0,0);
    }
    TextView chip(LinearLayout line,String text,boolean on,Runnable action){
        TextView b=label(line,text,14,on?Color.WHITE:accent,true);
        b.setTypeface(Look.medium());
        b.setBackground(Look.press(on?Look.brand(d(22)):Look.round(a.tint,d(22)),Look.fade(accent,50)));b.setMinHeight(d(44));b.setGravity(Gravity.CENTER);
        b.setOnClickListener(v->action.run());return b;
    }
    void history() {
        Journal j=new Journal(a.memory);
        title("Last 60 days",j.improvement());
        LinearLayout top=column();body.addView(top);
        LinearLayout controls=row();top.addView(controls);
        chip(controls,"Previous 30",offset==30,()->{offset=30;open(2);});
        chip(controls,"Recent 30",offset==0,()->{offset=0;open(2);});
        LinearLayout box=card(body);
        DateTimeFormatter fmt=DateTimeFormatter.ofPattern("d MMM");
        int total=0,days=0;
        for(int i=offset;i<offset+30;i++){total+=j.finished[i];if(j.activity(i)>0)days++;}
        label(box,j.today.minusDays(offset+29).format(fmt)+" – "+j.today.minusDays(offset).format(fmt),18,ink,true);
        label(box,total+" completed  ·  "+days+" active days",14,soft,false);
        LinearLayout line=null;
        for(int i=29;i>=0;i--){
            if(i%6==5){line=row();box.addView(line);}
            int day=i+offset;
            LocalDate date=j.today.minusDays(day);
            TextView b=chip(line,""+date.getDayOfMonth(),j.activity(day)>0,()->detail(date.format(DateTimeFormatter.ofPattern("EEEE, d MMM yyyy")),j.summary(day)));
            b.setContentDescription(date.format(fmt)+", "+j.activity(day)+" entries");
            if(day==0)b.setText("Today");
            if(day==0)b.setTextSize(11);
        }
        label(box,"Filled dates have activity. Tap any date for details.",13,soft,false);
    }
    void meetings(){
        revision=Recap.revision;
        title("Meetings","");
        LinearLayout box=card(body);
        label(box,"Tell everyone before recording. Manual sessions keep the full audio on this phone.",14,soft,false);
        meeting=a.button(box,"Record meeting",0xff08695f,()->{
            if(!a.ensureNotifications(4))return;
            if(a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0){
                a.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},7);return;
            }
            a.startForegroundService(new Intent(a,Listener.class).setAction(Meeting.active?Meeting.END:Meeting.START));
        });
        LinearLayout session=row();box.addView(session);
        pause=a.button(session,"Pause",0,()->{Meeting.paused=!Meeting.paused;refresh();});move(pause,session);
        drop=a.button(session,"Discard",0xff49333c,()->new Look.Ask(a).setMessage("Stop and delete this recording?").setNegativeButton("Keep recording",null)
            .setPositiveButton("Discard",(x,k)->{Meeting.discard=true;a.startForegroundService(new Intent(a,Listener.class).setAction(Meeting.END));}).show());move(drop,session);
        a.button(box,"Search recordings",0,()->prompt("Search recordings","",text->{
            try {detail("Results",Recap.search(a,text));} catch(Exception e) {detail("Search","The recordings could not be read.");}
        }));
        TextView settings=label(box,a.memory.store.getBoolean("voiceLog",false)?"Auto highlights on  ›":"Auto highlights off  ›",14,accent,true);
        settings.setGravity(Gravity.CENTER_VERTICAL);settings.setMinHeight(d(36));
        settings.setOnClickListener(v->{open(3);panel(0);});
        LinearLayout list=card(body),filters=row();list.addView(filters);
        String[] names={"All","Meetings","Highlights"};
        for(int i=0;i<3;i++){
            int k=i;chip(filters,names[i],filter==i,()->{filter=k;pageIndex=0;open(1);});
        }
        ArrayList<File> files=new ArrayList<>();
        for(File f:Recap.files(a)){
            if(f.equals(Meeting.current))continue;
            if(filter==1&&!Recap.type(f).equals("Meeting"))continue;
            if(filter==2&&!f.getName().endsWith(".brief"))continue;
            files.add(f);
        }
        if(files.isEmpty()){empty(list,"people","Your recordings and highlights will appear here.");return;}
        int last=(files.size()-1)/4;
        pageIndex=Math.min(last,pageIndex);
        for(int i=pageIndex*4;i<Math.min(files.size(),pageIndex*4+4);i++){
            File f=files.get(i);
            boolean audio=f.getName().endsWith(".pcm");
            entry(list,audio?"wave":"spark",audio?Look.CORAL:Look.VIOLET,Recap.type(f)+(audio?" recording":" highlights"),Meeting.title(f),()->recording(f));
        }
        if(last>0){
            LinearLayout nav=row();list.addView(nav);
            chip(nav,"‹  Newer",false,()->{if(pageIndex>0){pageIndex--;open(1);}}).setAlpha(pageIndex>0?1f:0.35f);
            label(nav,(pageIndex+1)+" / "+(last+1),13,soft,true).setGravity(Gravity.CENTER);
            chip(nav,"Older  ›",false,()->{if(pageIndex<last){pageIndex++;open(1);}}).setAlpha(pageIndex<last?1f:0.35f);
        }
    }
    void recording(File f){
        String text="No transcript available.";
        try{text=Recap.read(Recap.note(f));}catch(IOException ignored){}
        final String transcript=text;
        boolean audio=f.getName().endsWith(".pcm");
        String summary=Highlights.brief(text,true);
        AlertDialog dialog=new Look.Ask(a).setTitle(Meeting.title(f))
            .setMessage(summary.isEmpty()?"No highlights found.":summary).setPositiveButton("Close",null)
            .setNegativeButton("Delete",(dlg,w)->new Look.Ask(a).setMessage("Delete this entry and its local backup text? Saved tasks stay in your list.")
                .setPositiveButton("Delete",(d,k)->{f.delete();Recap.note(f).delete();Archive.update(a);open(1);})
                .setNegativeButton("Cancel",null).show()).create();
        if(audio){
            LinearLayout buttons=column();
            a.button(buttons,"Play / stop",0xff25475f,()->Meeting.play(f));
            a.button(buttons,"Full transcript",0xff25475f,()->detail("Transcript",transcript));
            a.button(buttons,"Write minutes on Mac",0xff25475f,()->agent.minutes(transcript));
            dialog.setView(buttons);
        }
        dialog.show();
    }
}
