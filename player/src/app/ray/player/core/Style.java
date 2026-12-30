package app.ray.player.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import java.util.Calendar;
import org.json.JSONObject;

/** Appearance only. All writes are on the UI thread, values are cached for drawing. */
public enum Style {
    LAYOUT(0,"Макет",0,"Классика","Без обложки","Дашборд"),
    THEME(1,"Цветовая тема",0,Theme.NAMES),
    CUSTOM(1,"Свой цвет",0xFFDC3445),
    SAT(1,"Насыщенность Auto",10,percent()),
    BG(2,"Фон",1,"Чёрный","Обложка","Градиент","Фото Focus","Моё фото"),
    BLUR(2,"Размытие",0,percent()),
    SHADE(2,"Затемнение",8,percent()),
    TEXTURE(2,"Текстура",0,"Нет","Карбон","Матовый металл"),
    DRIFT(2,"Движение фона",0),
    SIZE(2,"Обложка",1,"160 dp","200 dp","224 dp"),
    RADIUS(2,"Скругление",1,"Нет","16 dp","32 dp","Круг"),
    REFLECT(2,"Отражение обложки",0),
    TITLE(3,"Название трека",1,"Меньше","Обычное","Крупнее"),
    ARTIST(3,"Исполнитель",1,"Меньше","Обычный","Крупнее"),
    MARQUEE(3,"Бегущая строка",1),
    NEXT(3,"Следующая строка",1),
    LEFT(3,"Время трека",0,"Длительность","Остаток"),
    THICK(3,"Полоса прогресса",1,"2 dp","4 dp","8 dp"),
    BUTTON(3,"Кнопки плеера",0,"Классика","Капсулы","Угловатые"),
    RIGHT(4,"Сторона",0,"Слева","Справа"),
    WIDTH(4,"Ширина",1,"72 dp","84 dp","96 dp"),
    DIGITS(4,"Громкость цифрами",0),
    BAR(4,"Цвет шкалы",0,"Как тема","Белый","Янтарный","Свой цвет"),
    QUICK(4,"Быстрый доступ",0,"Нет","Плеер","Звук","Телефон","Навигация","Караоке"),
    MUTE(4,"Кнопка звука",1),
    APPS(4,"Приложения в меню",1),
    EQ(4,"Эквалайзер в меню",1),
    ORDER(4,"Порядок меню",0),
    FONT(5,"Размер текста",2,"20 sp","24 sp","28 sp","32 sp","36 sp"),
    GAP(5,"Интервал",1,"Плотный","Обычный","Свободный"),
    ALIGN(5,"Выравнивание",1,"Слева","По центру","Справа"),
    LINES(5,"Строк вокруг текущей",2,"Только текущая","По одной","По две","Все видимые"),
    ACTIVE(5,"Активная строка",0,"Белая","Как тема","Янтарная","Свой цвет"),
    DIM(5,"Яркость остальных",4,percent()),
    LRC_BG(5,"Фон из обложки",0),
    MOTION(6,"Анимации",1),
    SPEED(6,"Переходы",1,"Быстрые","Обычные","Плавные"),
    SWAP(6,"Смена трека",1),
    COLOR_SPEED(6,"Переход цвета Auto",2,"Сразу","Быстро","Обычно","Медленно"),
    PRESS(6,"Отклик при нажатии",1),
    INTRO(7,"Заставка",1,"Выкл","Поворот авто","Статичная","Ford Performance"),
    LENGTH(7,"Длительность",1,"3,2 с","4,8 с","6,4 с"),
    BOOT(7,"Когда показывать",0,"При запуске","Только после загрузки Android"),
    LIGHTS(7,"Включение фар",1),
    BADGE(7,"Эмблема ST",0),
    MODE(8,"Режим",0,"Вручную","По времени","По габаритам"),
    NIGHT(8,"Ночной режим",0),
    FROM(8,"Начало ночи",20,hours()),
    UNTIL(8,"Начало дня",7,hours()),
    DAY_LEVEL(8,"Яркость днём",0,brightness()),
    NIGHT_LEVEL(8,"Яркость ночью",0,brightness()),
    NIGHT_SHADE(8,"Затемнение ночью",5,"0%","10%","20%","30%","40%","47%","60%","70%"),
    NIGHT_COLOR(8,"Ночная тема",0,nightColors()),
    EMPTY(9,"Без обложки",0,"Визуализатор","ST","Силуэт Focus"),
    SILHOUETTE(9,"Focus на пустом экране",0),
    TYPE(9,"Шрифт приборов",0,"Обычный","Узкий","Моноширинный");

    public static final String[] GROUPS={"Макет","Цвета","Фон и обложка","Плеер","Боковая панель","Караоке",
        "Анимации","Заставка","День и ночь","Автомобиль","Профили"};
    public static final String[] PROFILES={"Classic","Sport","Minimal","Night"};
    public static final String[] MENU={"Плеер","Приложения","Настройки","Эквалайзер"};
    public final int group, initial;
    public final String label;
    public final String[] choices;
    public int value;
    private static SharedPreferences prefs;
    private static Context app;
    public static boolean night;
    public static int version;
    public static boolean lightAvailable;
    private static String picture="";
    private static String order="0123";

    Style(int group,String label,int initial,String... options) {
        this.group=group; this.label=label; this.initial=value=initial;
        choices=options.length==0 ? new String[]{"Выкл","Вкл"} : options;
    }
    private static String[] percent() {
        String[] result=new String[11];
        for(int i=0;i<11;i++) result[i]=i*10+"%";
        return result;
    }
    private static String[] brightness() {
        String[] result=percent(); result[0]="Системная"; return result;
    }
    private static String[] hours() {
        String[] result=new String[24];
        for(int i=0;i<24;i++) result[i]=(i<10?"0":"")+i+":00";
        return result;
    }
    private static String[] nightColors() {
        String[] result=new String[Theme.NAMES.length+1];
        result[0]="Как днём";
        System.arraycopy(Theme.NAMES,0,result,1,Theme.NAMES.length);
        return result;
    }
    public boolean on(){return value!=0;}
    public String display(){
        if(this==CUSTOM) return String.format(java.util.Locale.ROOT,"#%06X",value&0xffffff);
        if(this==ORDER) return "Изменить";
        return choices[value];
    }
    public static int width(){return 72+12*WIDTH.value;}
    public static int size(){return SIZE.value==0?160:SIZE.value==1?200:224;}
    public static int radius(){return RADIUS.value==3?size()/2:RADIUS.value*16;}
    public static int thickness(){return 2<<THICK.value;}
    public static int color(int index,int accent){
        return index==1?0xffffffff:index==2?0xffffad29:index==3?CUSTOM.value:accent;
    }
    public static android.graphics.Typeface type(){
        return TYPE.value==2?android.graphics.Typeface.MONOSPACE:
            android.graphics.Typeface.create(TYPE.on()?"sans-serif-condensed":"sans-serif",1);
    }
    public static int menu(int i){return order.charAt(i)-'0';}
    public static void moveUp(int i){
        int j=(i+3)%4;
        char[] chars=order.toCharArray();
        char t=chars[i];chars[i]=chars[j];chars[j]=t;
        order=new String(chars);save();
    }
    public static String picture(){return picture;}
    public static void setPicture(String path){
        picture=path;
        BG.set(4);
        cleanPhotos();
    }
    private static void cleanPhotos(){
        java.io.File[] files=app.getFilesDir().listFiles();
        if(files==null)return;
        java.util.Set<String> used=new java.util.HashSet<>();
        used.add(picture);
        for(int i=0;i<PROFILES.length;i++)try{
            used.add(new JSONObject(prefs.getString("profile"+i,"{}")).optString("picture",""));
        }catch(org.json.JSONException ignored){}
        for(java.io.File file:files)if(file.getName().startsWith("wallpaper-") &&
            file.getName().endsWith(".jpg") && !used.contains(file.getAbsolutePath()))file.delete();
    }
    public static void init(Context context){
        app=context.getApplicationContext();
        prefs=app.getSharedPreferences("ray_theme",0);
        restore(prefs.getString("style",null));
    }
    private static void restore(String raw){
        JSONObject obj=new JSONObject();
        if(raw!=null) try{obj=new JSONObject(raw);}catch(Exception ignored){}
        for(Style key:values()){
            int n=obj.optInt(key.name(),key.initial);
            key.value=key==CUSTOM || n>=0 && n<key.choices.length?n:key.initial;
        }
        if(raw==null){
            THEME.value=Math.max(0,Math.min(Theme.NAMES.length-1,prefs.getInt("theme_id",0)));
            LAYOUT.value=Math.max(0,Math.min(2,prefs.getInt("layout_id",0)));
            NIGHT.value=prefs.getBoolean("night_mode",false)?1:0;
        }
        order=obj.optString("order","0123");
        picture=obj.optString("picture","");
        if(order.length()!=4 || !order.contains("0") || !order.contains("1") || !order.contains("2") || !order.contains("3")) order="0123";
        version++;
        checkNight();
    }
    public static boolean checkNight(){
        boolean old=night;
        int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        int start=FROM.value, end=UNTIL.value;
        boolean timed=NightSchedule.contains(hour,start,end);
        int light=-1;
        if(MODE.value==2) try{light=Settings.System.getInt(app.getContentResolver(),"mcu_light_state",-1);}catch(RuntimeException ignored){}
        lightAvailable=light==0||light==1;
        night=NightSchedule.resolve(MODE.value,NIGHT.on(),timed,light);
        return old!=night;
    }
    public void set(int n){value=n;save();}
    private static String snapshot(){
        JSONObject obj=new JSONObject();
        try{
            for(Style key:values()) obj.put(key.name(),key.value);
            obj.put("order",order); obj.put("picture",picture);
        }catch(org.json.JSONException e){throw new IllegalStateException(e);}
        return obj.toString();
    }
    private static void save(){
        version++;
        checkNight();
        prefs.edit().putString("style",snapshot()).putInt("theme_id",THEME.value)
             .putInt("layout_id",LAYOUT.value).putBoolean("night_mode",NIGHT.on()).apply();
    }
    public static void store(int index){prefs.edit().putString("profile"+index,snapshot()).apply();cleanPhotos();}
    public static void restoreSlot(int index){
        prefs.edit().remove("profile"+index).apply();
        load(index);
        cleanPhotos();
    }
    public static boolean stored(int index){return prefs.contains("profile"+index);}
    public static void load(int index){
        String data=prefs.getString("profile"+index,null);
        restore(data==null?"{}":data);
        if(data==null){
            if(index==1){THEME.value=6;EMPTY.value=1;TYPE.value=1;BADGE.value=1;DIGITS.value=1;SPEED.value=0;}
            if(index==2){LAYOUT.value=1;BG.value=0;MOTION.value=0;INTRO.value=0;WIDTH.value=0;}
            if(index==3){THEME.value=7;NIGHT.value=1;BG.value=0;}
        }
        save();
    }
    public static void reset(){restore("{}");save();cleanPhotos();}
}
