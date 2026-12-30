package app.ray.player.ui.layouts;

import android.content.Context;
import android.graphics.*;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import app.ray.player.core.*;
import app.ray.player.ui.components.PanelDialog;
import app.ray.player.ui.components.PlayerArt;

/** The category list and preview stay visible while the detail pane scrolls. */
final class AppearanceLayout extends BaseSubLayout {
    private final SettingsLayout.Callbacks cb;
    private final LinearLayout details;
    private final ScrollView scroll;
    private final TextView[] tabs=new TextView[Style.GROUPS.length];
    private final Preview preview;
    private int group;
    private int rendered=-1;
    private boolean shownNight;
    private int dp(int d){return UiFactory.dp(getContext(),d);}

    AppearanceLayout(Context ctx,Theme theme,Runnable back,SettingsLayout.Callbacks cb){
        super(ctx,theme,"Внешний вид",back);
        this.cb=cb;
        TextView profiles=chip("Профили");
        profiles.setOnClickListener(v->select(10));
        addHeaderRight(profiles,new LayoutParams(dp(112),dp(48)));
        LinearLayout body=new LinearLayout(ctx);
        LinearLayout left=column();
        preview=new Preview(ctx);
        preview.setContentDescription("Увеличить предпросмотр");
        preview.setOnClickListener(v->{
            if(group==7 && Style.INTRO.on()){cb.previewIntro();return;}
            Preview big=new Preview(ctx);
            big.setContentDescription("Закрыть предпросмотр");
            android.app.Dialog dialog=new android.app.Dialog(ctx,android.R.style.Theme_Black_NoTitleBar_Fullscreen);
            big.setOnClickListener(t->dialog.dismiss());
            dialog.setContentView(big);
            PanelDialog.track(dialog);
            dialog.show();
        });
        left.addView(preview,new LayoutParams(-1,dp(144)));
        LinearLayout sections=column();
        for(int i=0;i<tabs.length;i++){
            int index=i;
            TextView tab=chip(Style.GROUPS[i]);
            tabs[i]=tab;
            tab.setGravity(Gravity.CENTER_VERTICAL);
            tab.setPadding(dp(16),0,0,0);
            tab.setOnClickListener(v->select(index));
            sections.addView(tab,rowParams());
        }
        ScrollView nav=new ScrollView(ctx);
        nav.addView(sections);
        left.addView(nav,new LayoutParams(-1,0,1));
        body.addView(left,new LayoutParams(dp(240),-1));
        scroll=new ScrollView(ctx);
        scroll.setBackground(UiFactory.roundRect(ctx,Theme.BG_CARD,Theme.R_CARD,Theme.STROKE_SUBTLE));
        details=column();
        details.setPadding(dp(12),dp(10),dp(12),dp(14));
        scroll.addView(details);
        LayoutParams lp=new LayoutParams(0,-1,1);
        lp.leftMargin=dp(12);
        body.addView(scroll,lp);
        addView(body,new LayoutParams(-1,0,1));
    }
    private LinearLayout column(){
        LinearLayout box=new LinearLayout(getContext());box.setOrientation(VERTICAL);return box;
    }
    private TextView chip(String label){
        return UiFactory.makeChip(getContext(),label,Theme.BG_BTN,Theme.TEXT_MAIN);
    }
    private LayoutParams rowParams(){
        LayoutParams lp=new LayoutParams(-1,dp(48));lp.topMargin=dp(5);return lp;
    }
    private void select(int next){
        group=next;rendered=-1;applyTheme();
        scroll.scrollTo(0,0);
    }
    private void changed(){
        cb.onThemeOrLayoutChanged(true);
    }
    private void hint(String s){
        TextView t=new TextView(getContext());
        t.setText(s);t.setTextColor(Theme.TEXT_DIM);t.setTextSize(14);
        t.setPadding(dp(5),dp(8),dp(5),dp(8));
        details.addView(t);
    }
    private TextView action(String label,Runnable task){
        TextView button=chip(label);
        button.setOnClickListener(v->task.run());
        details.addView(button,rowParams());
        return button;
    }
    private void option(Style key){
        if(key==Style.ORDER){
            hint("Порядок меню · нажми пункт, чтобы поднять его выше");
            for(int i=0;i<4;i++){
                final int index=i;
                action("↑   "+Style.MENU[Style.menu(i)],()->{Style.moveUp(index);changed();});
            }
            return;
        }
        LinearLayout row=new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=new TextView(getContext());
        title.setText(key.label);title.setTextColor(Theme.TEXT_MAIN);title.setTextSize(15);
        title.setPadding(dp(6),0,dp(5),0);
        row.addView(title,new LayoutParams(0,-2,1));
        TextView value=chip(key==Style.NIGHT && Style.MODE.on() ? (Style.night?"Авто · ночь":"Авто · день") : key.display());
        value.setPadding(dp(4),0,dp(4),0);
        boolean toggle=key.choices.length==2 && key.choices[0].equals("Выкл");
        if(toggle && (key==Style.NIGHT ? Style.night : key.on())){
            value.setTextColor(theme.accentText);
            value.setBackground(UiFactory.roundRect(getContext(),theme.accent,Theme.R_CHIP,0));
        } else if(key==Style.CUSTOM){
            value.setBackground(UiFactory.roundRect(getContext(),Theme.BG_BTN,Theme.R_CHIP,key.value));
        }
        row.addView(value,new LayoutParams(dp(162),-1));
        row.setOnClickListener(v->{
            if(key==Style.CUSTOM){customColor();return;}
            if(toggle){set(key,1-key.value);return;}
            String[] options=key.choices.clone();
            options[key.value]="✓  "+options[key.value];
            new PanelDialog(getContext(),theme).setTitle(key.label)
                .setItems(options,(dialog,i)->set(key,i)).show();
        });
        details.addView(row,rowParams());
    }
    private void set(Style key,int index){
        if(key==Style.BG && index==4 && PlayerArt.custom()==null){cb.pickPhoto();return;}
        if(key==Style.NIGHT){index=Style.night?0:1;Style.MODE.value=0;}
        if((key==Style.FROM && index==Style.UNTIL.value)||(key==Style.UNTIL && index==Style.FROM.value)){
            PanelDialog.notifyUser(getContext(),"Время начала дня и ночи должно отличаться");return;
        }
        key.set(index);changed();
    }
    private void customColor(){
        EditText input=new EditText(getContext());
        input.setSingleLine(true);input.setText(Style.CUSTOM.display());input.selectAll();
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        LinearLayout colors=column();
        LinearLayout palette=new LinearLayout(getContext());
        int[] samples={0xffe0122d,0xffffad29,0xff38cf91,0xff00c8ff,0xff536aff,0xffae6afe,0xffd0dbe4};
        for(int rgb:samples){
            View swatch=new View(getContext());
            String hex=String.format(java.util.Locale.ROOT,"#%06X",rgb&0xffffff);
            swatch.setContentDescription(hex);
            swatch.setBackground(UiFactory.roundRect(getContext(),rgb,12,0));
            swatch.setOnClickListener(v->{input.setText(hex);input.setSelection(hex.length());});
            LayoutParams params=new LayoutParams(0,dp(48),1);
            params.setMargins(dp(2),0,dp(2),dp(8));
            palette.addView(swatch,params);
        }
        colors.addView(palette);colors.addView(input);
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable t){}
            public void onTextChanged(CharSequence t,int a,int b,int c){
                String hex=t.toString();
                if(hex.matches("#?[0-9a-fA-F]{6}")){
                    int rgb=Color.parseColor(hex.startsWith("#")?hex:"#"+hex);
                    input.setBackground(UiFactory.roundRect(getContext(),Theme.BG_BTN,Theme.R_CHIP,rgb));
                    input.setPadding(dp(12),0,dp(12),0);
                }
            }
        });
        PanelDialog picker=new PanelDialog(getContext(),theme).setTitle("Цвет · #RRGGBB").setView(colors)
            .setNegativeButton("Отмена",null).setPositiveButton("Применить",null).show();
        picker.positiveButton().setOnClickListener(v->{
            String hex=input.getText().toString().trim();
            if(!hex.matches("#?[0-9a-fA-F]{6}")){input.setError("Например, #E71237");return;}
            Style.THEME.value=8;
            Style.CUSTOM.set(Color.parseColor(hex.startsWith("#")?hex:"#"+hex));
            picker.dismiss();changed();
        });
    }
    private void profiles(){
        hint("Нажми для применения. Удерживай профиль со звездой для возврата исходного вида.");
        for(int i=0;i<4;i++){
            final int slot=i;
            LinearLayout row=new LinearLayout(getContext());
            TextView apply=chip(Style.PROFILES[i]+(Style.stored(i)?"  ★":""));
            apply.setOnClickListener(v->{
                Style.load(slot);changed();
                PanelDialog.notifyUser(getContext(),"Применён профиль "+Style.PROFILES[slot]);
            });
            if(Style.stored(slot)) apply.setOnLongClickListener(v->{
                new PanelDialog(getContext(),theme).setTitle("Вернуть исходный "+Style.PROFILES[slot]+"?")
                    .setMessage("Записанный вариант будет удалён. Остальные профили сохранятся.")
                    .setNegativeButton("Отмена",null).setPositiveButton("Вернуть",(d,w)->{
                        Style.restoreSlot(slot);changed();
                    }).show();
                return true;
            });
            row.addView(apply,new LayoutParams(0,-1,1));
            TextView save=chip("Записать");
            save.setOnClickListener(v->new PanelDialog(getContext(),theme)
                .setTitle("Записать в "+Style.PROFILES[slot]+"?")
                .setMessage("Текущее оформление заменит профиль в этом слоте.")
                .setNegativeButton("Отмена",null).setPositiveButton("Записать",(d,w)->{
                    Style.store(slot);select(10);
                }).show());
            LayoutParams lp=new LayoutParams(dp(136),-1);lp.leftMargin=dp(8);
            row.addView(save,lp);
            details.addView(row,rowParams());
        }
        action("Сбросить оформление",()->new PanelDialog(getContext(),theme)
            .setTitle("Вернуть исходное оформление?").setMessage("Сохранённые профили останутся.")
            .setNegativeButton("Отмена",null).setPositiveButton("Сбросить",(d,w)->{
                Style.reset();changed();
            }).show()).setTextColor(0xffff9999);
    }
    @Override public void onOpen(){rendered=-1;refresh();}
    @Override public void applyTheme(){if(getVisibility()==VISIBLE)refresh();}
    private void refresh(){
        preview.invalidate();
        if(rendered==Style.version && preview.lastAccent==theme.accent && shownNight==Style.night)return;
        shownNight=Style.night;
        rendered=Style.version;
        preview.lastAccent=theme.accent;
        for(int i=0;i<tabs.length;i++){
            tabs[i].setBackground(UiFactory.roundRect(getContext(),i==group?theme.accent:Theme.BG_BTN,Theme.R_CHIP,0));
            tabs[i].setTextColor(i==group?theme.accentText:Theme.TEXT_MAIN);
        }
        details.removeAllViews();
        TextView heading=new TextView(getContext());
        heading.setText(Style.GROUPS[group]);heading.setTextColor(Theme.TEXT_MAIN);
        heading.setTextSize(18);heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setPadding(dp(6),dp(3),0,dp(6));details.addView(heading);
        if(group==10){profiles();return;}
        if(group==0){
            for(int i=0;i<3;i++){
                final int index=i;
                TextView b=action(Style.LAYOUT.choices[i],()->set(Style.LAYOUT,index));
                if(i==Style.LAYOUT.value){
                    b.setTextColor(theme.accentText);
                    b.setBackground(UiFactory.roundRect(getContext(),theme.accent,Theme.R_CHIP,0));
                }
            }
            hint("Изменения сохраняются сразу. Для сравнения вариантов используй профили.");
            return;
        }
        for(Style key:Style.values())if(key.group==group){
            option(key);
            if(key==Style.BG)action("Выбрать фото…",cb::pickPhoto);
        }
        if(group==7){
            if(Style.INTRO.on())action("Посмотреть заставку",cb::previewIntro);
            if(!Style.MOTION.on())hint("Анимации выключены. Вместо поворота показывается кадр.");
        }
        if(group==1)hint("Нажми образец или введи цвет в формате #RRGGBB. Насыщенность меняет только тему Auto.");
        if(group==8){
            hint("Сейчас "+(Style.night?"ночь":"день")+". Ручное переключение отключает автоматику.");
            if(Style.MODE.value==2)hint(Style.lightAvailable?"Источник — сигнал магнитолы":"Сигнал недоступен. Используется расписание.");
        }
    }

    private final class Preview extends View {
        int lastAccent;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Bitmap art,bg,cover,still;
        int revision=-1,category=-1,color;
        Preview(Context ctx){super(ctx);}
        void box(Canvas c,float x,float y,float w,float h,float r,int rgb){
            p.setColor(rgb);c.drawRoundRect(new RectF(x,y,x+w,y+h),r,r,p);
        }
        void text(Canvas c,String s,float x,float y,float size,int rgb){
            p.setColor(rgb);p.setTextSize(size);p.setTypeface(Style.type());c.drawText(s,x,y,p);
        }
        @Override protected void onDraw(Canvas c){
            c.scale(getWidth()/800f,getHeight()/480f);
            int a=theme.accent;
            Bitmap track=cb.previewCover();
            if(revision!=Style.version || color!=a || category!=group || cover!=track){
                color=a;revision=Style.version;category=group;cover=track;
                if(group==7)still=BitmapFactory.decodeResource(getResources(),
                    Style.LIGHTS.on()?app.ray.player.R.drawable.still_on:app.ray.player.R.drawable.still_off);
                else still=null;
                Bitmap sample=track==null?PlayerArt.car(getContext()):track;
                art=PlayerArt.artwork(sample,Style.size(),Style.radius());
                bg=PlayerArt.background(getContext(),sample,a,342,166,group==5);
            }
            c.drawColor(0xff08090b);
            if(group==7){
                if(Style.INTRO.value==3)text(c,"Ford   PERFORMANCE",151,253,42,Color.WHITE);
                else if(Style.INTRO.on())PlayerArt.fit(c,still,800,480);
                else text(c,"Заставка отключена",198,248,40,Theme.TEXT_DIM);
                if(Style.BADGE.on() && Style.INTRO.on()){c.translate(350,392);PlayerArt.badge(c,100,64,false,getContext());}
                return;
            }
            int width=Style.width(),x=Style.RIGHT.on()?800-width:0;
            box(c,x+10,20,width-20,56,12,Theme.BG_BTN);
            text(c,"≡",x+27,62,38,Color.WHITE);
            box(c,x+16,96,width-32,352,12,0xff292e37);
            box(c,x+16,260,width-32,188,12,Style.color(Style.BAR.value,a));
            if(Style.DIGITS.on())text(c,"18",x+22,226,30,Color.WHITE);
            c.translate(Style.RIGHT.on()?12:width+12,12);
            int w=800-width-24;
            if(group==5){
                if(Style.LRC_BG.on())c.drawBitmap(bg,null,new Rect(0,0,w,450),p);
                p.setTextAlign(Style.ALIGN.value==1?Paint.Align.CENTER:Style.ALIGN.value==0?Paint.Align.LEFT:Paint.Align.RIGHT);
                int xx=Style.ALIGN.value==1?w/2:Style.ALIGN.value==0?24:w-24;
                int count=Math.min(3,Style.LINES.value);
                for(int i=-count;i<=count;i++)text(c,i==0?"Текущая строка":"Текст песни",xx,230+i*(46+Style.GAP.value*10),
                    20+Style.FONT.value*4,i==0?(Style.ACTIVE.on()?Style.color(Style.ACTIVE.value,a):Color.WHITE):
                        (Style.DIM.value*255/10<<24)|0xffffff);
                p.setTextAlign(Paint.Align.LEFT);return;
            }
            p.setAlpha(255);
            c.drawBitmap(bg,null,new Rect(0,0,w,330),p);
            int left=28;
            if(!Style.LAYOUT.on()){
                if(group==9 || track==null && Style.EMPTY.on()){
                    c.save();c.translate(20,66);PlayerArt.badge(c,200,200,Style.SILHOUETTE.on()||Style.EMPTY.value==2,getContext());c.restore();
                }else c.drawBitmap(art,20,(330-art.getHeight())/2,p);
                left=Style.size()+44;
            }
            int end=Style.LAYOUT.value==2?w-235:w-24;
            if(Style.LAYOUT.value==2){box(c,w-210,0,210,330,16,Theme.BG_BTN);text(c,"12:30",w-188,165,52,a);}
            text(c,"Focus ST",left,133,32+4*(Style.TITLE.value-1),Color.WHITE);
            text(c,"Moondust Silver",left,170,20+3*(Style.ARTIST.value-1),0xffbec4cd);
            box(c,left,190,end-left-106,Style.thickness(),3,a);
            text(c,Style.LEFT.on()?"−2:34":"3:58",end-82,205,20,Color.WHITE);
            text(c,"Текущая строка",left,242,22,Color.WHITE);
            if(Style.NEXT.on())text(c,"Следующая строка",left,270,20,Theme.TEXT_DIM);
            for(int i=0;i<3;i++){
                float bw=(w-24)/3f;
                box(c,i*(bw+12),346,bw,106,Style.BUTTON.value==1?52:Style.BUTTON.value==2?4:16,i==1?a:Theme.BG_BTN);
                text(c,i==1?"▶":i==0?"‹‹":"››",i*(bw+12)+bw/2-22,414,43,i==1?theme.accentText:Color.WHITE);
            }
        }
    }
}
