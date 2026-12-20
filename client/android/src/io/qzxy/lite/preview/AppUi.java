// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.View;

/** The app's colours and native outline icon family. No font glyph icons. */
final class AppUi {
 /**
  * The palette every screen draws from. Deliberately not {@code final}: 外观与主题 repaints the app by
  * rewriting these six values before a page is built, which is why no view needs to know whether it
  * is being drawn light or dark. {@link Theme#load} owns them; nothing else may assign.
  */
 static int BG=0xfff2f4fa,SURFACE=0xffffffff,INK=0xff141d30,MUTED=0xff586479,ACCENT=0xff0964d9,LINE=0xffdee4ef,SOFT=0xffe6efff;
 /**
  * Text and icons drawn on top of {@link #ACCENT}. White while the accent is a dark blue; the dark
  * theme lightens the accent for legibility on a dark page, and white on that would be the one
  * label nobody can read.
  */
 static int ON_ACCENT=0xffffffff;
 /** Destructive actions only: deleting a timetable, wiping local data. */
 static final int DANGER=0xffc0392b;
 static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
 /**
  * The widest column of text the app draws. Past this, extra pixels become margin rather than
  * longer lines: Chinese body text at 13sp stops being readable well before a tablet's 800dp.
  */
 static final int READABLE_WIDTH=560;
 /** The screen's width in dp, which is what every layout decision below is actually about. */
 static int widthDp(Context c){
  android.util.DisplayMetrics m=c.getResources().getDisplayMetrics();
  return Math.round(m.widthPixels/Math.max(1f,m.density));
 }
 /**
  * Horizontal page margin for a content column. Small phones tighten the margin so the timetable's
  * seven columns and the four shortcut tiles keep their width; tablets widen it so the content
  * stays a readable column instead of stretching edge to edge.
  */
 static int side(Context c,int base){
  int width=widthDp(c),margin=base;
  if(width<340)margin=Math.max(6,base-4);
  else if(width>READABLE_WIDTH+2*base)margin=base+(width-READABLE_WIDTH-2*base)/2;
  return dp(c,margin);
 }
 /** True on the narrowest phones, where four-across rows and fixed icon sizes stop fitting. */
 static boolean compact(Context c){return widthDp(c)<360;}
 /** The installed version, so footers never drift out of date. */
 static String version(Context c){try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception unknown){return "";}}
 static GradientDrawable shape(Context c,int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(c,radius));return g;}
 static GradientDrawable outlined(Context c,int fill,int radius,int stroke){GradientDrawable g=shape(c,fill,radius);g.setStroke(Math.max(1,dp(c,1)),stroke);return g;}
 static void press(View v,int fill,int radius){v.setBackground(new RippleDrawable(ColorStateList.valueOf((0x1f<<24)|(ACCENT&0xffffff)),shape(v.getContext(),fill,radius),null));v.setFocusable(true);}
 static Drawable icon(Context c,String name,int color,int size){Icon d=new Icon(name,color);d.setBounds(0,0,dp(c,size),dp(c,size));return d;}
 static final class Icon extends Drawable {
  final String name;final Paint p=new Paint(3);int color;
  Icon(String n,int c){name=n;color=c;}
  void line(Canvas c,float a,float b,float x,float y){c.drawLine(a,b,x,y,p);}
  void rect(Canvas c,float a,float b,float x,float y){c.drawRoundRect(a,b,x,y,2,2,p);}
  @Override public void draw(Canvas c){int save=c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/24f,getBounds().height()/24f);p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.7f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
   switch(name){
    case "back":line(c,14,5,7,12);line(c,7,12,14,19);break;
    case "refresh":c.drawArc(4,4,20,20,35,290,false,p);line(c,20,4,20,9);line(c,15,9,20,9);break;
    case "current-week":c.drawCircle(12,12,7,p);line(c,12,2,12,5);line(c,12,19,12,22);line(c,2,12,5,12);line(c,19,12,22,12);p.setStyle(Paint.Style.FILL);c.drawCircle(12,12,2,p);break;
    case "info":c.drawCircle(12,12,9,p);line(c,12,11,12,17);c.drawCircle(12,7.5f,.4f,p);break;
    case "user":c.drawCircle(12,8,3.5f,p);c.drawArc(4,13,20,25,190,160,false,p);break;
    case "calendar":rect(c,3,5,21,21);line(c,3,10,21,10);line(c,8,3,8,7);line(c,16,3,16,7);line(c,7,14,10,14);line(c,14,14,17,14);break;
    case "today":rect(c,4,3,20,21);line(c,8,8,16,8);line(c,8,12,16,12);line(c,8,16,13,16);break;
    // 底栏「今日」的房屋图标：屋顶两斜边 + 墙体 + 门。与 today 的文档形区分，避免两个入口混淆。
    case "home":line(c,3,11,12,4);line(c,12,4,21,11);line(c,5.5f,10,5.5f,20);line(c,18.5f,10,18.5f,20);line(c,4.5f,20,19.5f,20);rect(c,10,14,14,20);break;
    case "pay":rect(c,3,5,21,19);line(c,3,10,21,10);line(c,6,15,10,15);break;
    case "parcel":rect(c,4,5,20,20);line(c,4,10,20,10);line(c,12,5,12,10);line(c,9,15,15,15);break;
    case "water":Path drop=new Path();drop.moveTo(12,2);drop.cubicTo(9,7,5,10,5,15);drop.cubicTo(5,24,19,24,19,15);drop.cubicTo(19,10,15,7,12,2);c.drawPath(drop,p);break;
    case "score":rect(c,4,3,20,21);line(c,8,9,16,9);line(c,8,13,13,13);line(c,8,17,13,17);line(c,15,16,16.6f,18);line(c,16.6f,18,19,15);break;
    case "room":rect(c,3,4,21,20);line(c,13,4,13,20);c.drawCircle(16.5f,12,.9f,p);line(c,3,20,21,20);break;
    case "torch":Path bolt=new Path();bolt.moveTo(13.4f,2.5f);bolt.lineTo(6.6f,13.2f);bolt.lineTo(11,13.2f);bolt.lineTo(10.2f,21.5f);bolt.lineTo(17.4f,10.6f);bolt.lineTo(12.8f,10.6f);bolt.close();c.drawPath(bolt,p);break;
    // 橘猫快跑：两只尖耳 + 圆脸与胡须。和跳一跳的闪电区分开，也不借用已删除的橘猫棋子资源。
    case "cat":Path face=new Path();face.moveTo(5.4f,9.6f);face.lineTo(4.6f,3.8f);face.lineTo(9.6f,6.8f);
     face.quadTo(12,6f,14.4f,6.8f);face.lineTo(19.4f,3.8f);face.lineTo(18.6f,9.6f);
     face.quadTo(20.4f,11.6f,19.8f,14.4f);face.quadTo(18.8f,19.4f,12,19.6f);
     face.quadTo(5.2f,19.4f,4.2f,14.4f);face.quadTo(3.6f,11.6f,5.4f,9.6f);face.close();c.drawPath(face,p);
     p.setStyle(Paint.Style.FILL);c.drawCircle(9.2f,12.6f,1f,p);c.drawCircle(14.8f,12.6f,1f,p);c.drawCircle(12,15.2f,.8f,p);p.setStyle(Paint.Style.STROKE);
     line(c,2.6f,13.4f,5.6f,14f);line(c,2.8f,16.2f,5.8f,15.6f);line(c,21.4f,13.4f,18.4f,14f);line(c,21.2f,16.2f,18.2f,15.6f);break;
    case "down":line(c,7,10,12,15);line(c,12,15,17,10);break;
    // 主题色卡片右下角那两个记号：选中是勾，没选中是加号（点进去自己调）。
    case "check":line(c,5,12.6f,10,17.4f);line(c,10,17.4f,19,7.4f);break;
    // 学生评价：一颗五角星。评分这件事没有比它更省笔画的记号，也不会和成绩的名单、
    // 学业情况的勾混成同一个入口。
    case "eval":Path star=new Path();for(int i=0;i<10;i++){double angle=-Math.PI/2+i*Math.PI/5;float r=(i%2==0)?8.8f:3.9f;
     float x=(float)(12+Math.cos(angle)*r),y=(float)(12+Math.sin(angle)*r);if(i==0)star.moveTo(x,y);else star.lineTo(x,y);}
     star.close();c.drawPath(star,p);break;
    case "plus":line(c,12,5,12,19);line(c,5,12,19,12);break;
    // 意见反馈：one envelope for the address, two heads for the group chat.
    case "mail":rect(c,3,5.4f,21,18.6f);line(c,3.6f,6.6f,12,13);line(c,12,13,20.4f,6.6f);break;
    case "group":c.drawCircle(8.6f,8.6f,3.1f,p);c.drawArc(2.6f,13.2f,14.6f,24.4f,192,156,false,p);c.drawCircle(16.6f,9.6f,2.5f,p);c.drawArc(13.2f,14.2f,21.6f,23.6f,200,148,false,p);break;
    // Two official sites, two different marks: a portico for the university, a globe for the college.
    case "school":line(c,3.2f,9.6f,12,3.6f);line(c,12,3.6f,20.8f,9.6f);line(c,4.2f,9.6f,19.8f,9.6f);line(c,6.6f,11.4f,6.6f,18.6f);line(c,12,11.4f,12,18.6f);line(c,17.4f,11.4f,17.4f,18.6f);line(c,3.8f,20.4f,20.2f,20.4f);break;
    case "globe":c.drawCircle(12,12,8.6f,p);line(c,3.4f,12,20.6f,12);c.drawOval(7.6f,3.5f,16.4f,20.5f,p);break;
    // 扫码：取景框的四只角加一条扫描线。以前这个位置没有画法，落到 default 的占位框上，
    // 同一个「趣智校园」在今日页和校园页看起来像两个不同的东西。
    case "scan":line(c,3.4f,8.6f,3.4f,4.6f);line(c,3.4f,4.6f,7.4f,4.6f);line(c,16.6f,4.6f,20.6f,4.6f);line(c,20.6f,4.6f,20.6f,8.6f);line(c,20.6f,15.4f,20.6f,19.4f);line(c,20.6f,19.4f,16.6f,19.4f);line(c,7.4f,19.4f,3.4f,19.4f);line(c,3.4f,19.4f,3.4f,15.4f);line(c,5,12,19,12);break;
    // 教务系统：一顶学士帽。不用 school 的牌坊——那是学校官网，两个入口不该长一个样。
    case "cap":Path cap=new Path();cap.moveTo(2.8f,8.6f);cap.lineTo(12,3.6f);cap.lineTo(21.2f,8.6f);cap.lineTo(12,13.6f);cap.close();c.drawPath(cap,p);
     Path gown=new Path();gown.moveTo(6.8f,10.9f);gown.lineTo(6.8f,15.2f);gown.quadTo(12,18.6f,17.2f,15.2f);gown.lineTo(17.2f,10.9f);c.drawPath(gown,p);
     line(c,21.2f,8.6f,21.2f,14.4f);break;
    // 更多：三个实心点。同样是以前缺一个画法。
    case "more":p.setStyle(Paint.Style.FILL);c.drawCircle(12,5.8f,1.3f,p);c.drawCircle(12,12,1.3f,p);c.drawCircle(12,18.2f,1.3f,p);break;
    case "menu":line(c,4,6,20,6);line(c,4,12,20,12);line(c,4,18,20,18);break;
    // 接收预览版更新：一只锥形瓶。实验性构建的通用记号，也不会和「更新日志」的刷新箭头看成一个东西。
    case "beaker":Path beaker=new Path();beaker.moveTo(9.2f,3.6f);beaker.lineTo(14.8f,3.6f);
     beaker.moveTo(10.6f,3.6f);beaker.lineTo(10.6f,9.6f);beaker.lineTo(5.6f,18.2f);
     beaker.quadTo(4.6f,20.4f,7,20.4f);beaker.lineTo(17,20.4f);beaker.quadTo(19.4f,20.4f,18.4f,18.2f);
     beaker.lineTo(13.4f,9.6f);beaker.lineTo(13.4f,3.6f);c.drawPath(beaker,p);line(c,7.4f,14.6f,16.6f,14.6f);break;
    // 外观与主题：一个填掉一半的圆。这是「明与暗」四个字最省画笔的写法，也不必借用太阳或月亮
    // ——那两个都被天气预报用烂了，在这里还容易被读成天气。
    case "theme":c.drawCircle(12,12,8.4f,p);p.setStyle(Paint.Style.FILL);
     Path half=new Path();half.addArc(3.6f,3.6f,20.4f,20.4f,90,180);half.close();c.drawPath(half,p);
     p.setStyle(Paint.Style.STROKE);break;
    // Solid triangle, not the outline chevron: it has to read as "this opens a list". It fills most
    // of the 24dp box rather than a corner of it — a triangle that only spans a third of its frame
    // disappears next to 20sp text, which is exactly what happened at the old 8×5.5 shape.
    case "caret":p.setStyle(Paint.Style.FILL);Path tri=new Path();tri.moveTo(6.6f,8.4f);tri.lineTo(17.4f,8.4f);tri.lineTo(12,16.4f);tri.close();c.drawPath(tri,p);break;
    default:line(c,3,9,3,3);line(c,3,3,9,3);line(c,15,3,21,3);line(c,21,3,21,9);line(c,3,15,3,21);line(c,3,21,9,21);line(c,15,21,21,21);line(c,21,21,21,15);line(c,7,12,17,12);
   }c.restoreToCount(save);
  }
  @Override public void setAlpha(int a){p.setAlpha(a);}
  @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
  @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
}
