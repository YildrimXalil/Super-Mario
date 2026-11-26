package com.ibrohim.supermariomini;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.Bundle;
import android.os.Handler;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Iterator;

public class MainActivity extends Activity {
    private GameView gameView;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        gameView = new GameView();
        setContentView(gameView);
        enterImmersiveMode();
    }

    @Override protected void onResume() {
        super.onResume();
        if (gameView != null) gameView.setHostResumed(true);
    }

    @Override protected void onPause() {
        if (gameView != null) gameView.setHostResumed(false);
        super.onPause();
    }

    @Override public void onBackPressed() {
        if (gameView != null && gameView.handleBackPress()) return;
        super.onBackPressed();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) enterImmersiveMode();
    }

    private void enterImmersiveMode() {
        int flags = View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private static final class GameView extends View {
        private static final int W = 800, H = 450;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Handler handler = new Handler();
        private final ArrayList<RectF> platforms = new ArrayList<>(), coins = new ArrayList<>(), enemies = new ArrayList<>(), bricks = new ArrayList<>(), shots = new ArrayList<>();
        private final ArrayList<Float> enemyDirs = new ArrayList<>();
        private final RectF flag = new RectF(740, 240, 752, 380);
        private Bitmap meadowBackground;
        private final Bitmap[] stageBackgrounds = new Bitmap[10];
        private final String[] stageNames = {"Machu Picchu", "Misr ehromlari", "Santorini", "Buyuk Xitoy devori", "Parij", "Rim Kolizeyi", "Katta Kanyon", "Shimol yog'dusi", "Tropik orol", "Sharsharalar vodiysi"};
        private int selectedStage, weapon = -1, fireAmmo, boomerangAmmo, shieldCharges;
        private long shieldUntil;
        private SoundPool soundPool;
        private MediaPlayer musicPlayer;
        private int coinSfx, jumpSfx, stompSfx, purchaseSfx;
        private SharedPreferences prefs;
        private float marioX, marioY, velY, scale, offsetX, offsetY;
        private boolean left, right, jump, onGround, gameOver, gameWon, shopOpen, settingsOpen, paused, gameStarted, audioEnabled = true, musicReady, hostResumed = true;
        private boolean jumpBoost, goldOutfit;
        private int score, wallet, lives = 3, bonusLives, invulnerability, trackIndex;
        private final int[] trackResources = {R.raw.track_01, R.raw.track_02, R.raw.track_03, R.raw.track_04, R.raw.track_05};
        private final String[] trackNames = {
            "Vadim Kazachenko — Догорает свеча", "Dadahon Hasanov — Ayollar", "Qahramon Toshkent",
            "Ibroximbek Qo‘rboshi", "Biz qahramonlarmiz — Nashid"
        };
        private long frameNo;
        private String shopMessage = "Uchta maxsus buyumdan birini tanlang";
        private final Runnable frame = new Runnable() {
            @Override public void run() { updateGame(); invalidate(); handler.postDelayed(this, 16); }
        };

        GameView() {
            super(MainActivity.this);
            prefs = MainActivity.this.getSharedPreferences("super_mini_save", MODE_PRIVATE);
            wallet = prefs.getInt("wallet", 3);
            audioEnabled = prefs.getBoolean("audio_enabled", true);
            if (!prefs.contains("wallet")) prefs.edit().putInt("wallet", wallet).apply();
            jumpBoost = prefs.getBoolean("jump_boost", false);
            goldOutfit = prefs.getBoolean("gold_outfit", false);
            bonusLives = prefs.getInt("bonus_lives", 0);
            trackIndex = Math.max(0, Math.min(trackResources.length - 1, prefs.getInt("track_index", 0)));
            try (InputStream image = getAssets().open("level_meadow.png")) {
                meadowBackground = BitmapFactory.decodeStream(image);
            } catch (IOException ignored) { meadowBackground = null; }
            String[] stageFiles = {"stage_01.jpg","stage_02.jpg","stage_03.jpg","stage_04.jpg","stage_05.jpg","stage_06.jpg","stage_07.jpg","stage_08.jpg","stage_09.jpg","stage_10.jpg"};
            selectedStage = Math.max(0, Math.min(9, prefs.getInt("stage", 0)));
            fireAmmo=prefs.getInt("fire_ammo",0); boomerangAmmo=prefs.getInt("boomerang_ammo",0); shieldCharges=prefs.getInt("shield_charges",0);
            for(int i=0;i<stageFiles.length;i++) try(InputStream image=getAssets().open("stages/"+stageFiles[i])) { stageBackgrounds[i]=BitmapFactory.decodeStream(image); } catch(IOException ignored) { }
            resetGame();
        }

        private void resetGame() {
            platforms.clear(); coins.clear(); enemies.clear(); enemyDirs.clear(); bricks.clear(); shots.clear();
            marioX = 60; marioY = 300; velY = 0; score = 0; lives = 3 + bonusLives;
            onGround = false; gameOver = false; gameWon = false; shopOpen = false; settingsOpen = false; paused = false;
            platforms.add(new RectF(0,380,350,450)); platforms.add(new RectF(410,380,800,450));
            int v=selectedStage;
            platforms.add(new RectF(150+(v*23)%75,285,270+(v*23)%75,305)); platforms.add(new RectF(345+(v*17)%65,210,465+(v*17)%65,230)); platforms.add(new RectF(535-(v*11)%65,275,645-(v*11)%65,295));
            bricks.add(new RectF(300,320,336,356)); bricks.add(new RectF(336,320,372,356)); bricks.add(new RectF(465,265,501,301)); bricks.add(new RectF(465,229,501,265));
            coins.add(new RectF(210,245,228,263)); coins.add(new RectF(250,245,268,263)); coins.add(new RectF(400,175,418,193)); coins.add(new RectF(580,235,598,253));
            enemies.add(new RectF(230,350,260,380)); enemyDirs.add(2f); enemies.add(new RectF(520,350,550,380)); enemyDirs.add(-2f);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            startAudio();
            handler.post(frame);
        }

        void setHostResumed(boolean resumed) {
            hostResumed = resumed;
            if (!resumed) {
                handler.removeCallbacks(frame);
                if (musicPlayer != null && musicReady && musicPlayer.isPlaying()) musicPlayer.pause();
            } else {
                handler.removeCallbacks(frame);
                handler.post(frame);
                if (audioEnabled && musicPlayer != null && musicReady && !musicPlayer.isPlaying()) musicPlayer.start();
            }
        }

        boolean handleBackPress() {
            if (settingsOpen) settingsOpen = false;
            else if (shopOpen) shopOpen = false;
            else if (paused) paused = false;
            else if (gameStarted && !gameOver && !gameWon) paused = true;
            else return false;
            left = right = false;
            invalidate();
            return true;
        }

        @Override protected void onDetachedFromWindow() {
            handler.removeCallbacks(frame);
            if (musicPlayer != null) { try { if (musicPlayer.isPlaying()) musicPlayer.stop(); } catch (IllegalStateException ignored) {} musicPlayer.release(); musicPlayer = null; }
            if (soundPool != null) { soundPool.release(); soundPool = null; }
            super.onDetachedFromWindow();
        }

        private void startAudio() {
            AudioAttributes attrs = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            soundPool = new SoundPool.Builder().setMaxStreams(5).setAudioAttributes(attrs).build();
            try {
                coinSfx = soundPool.load(getAssets().openFd("coin.wav"), 1);
                jumpSfx = soundPool.load(getAssets().openFd("jump.wav"), 1);
                stompSfx = soundPool.load(getAssets().openFd("stomp.wav"), 1);
                purchaseSfx = soundPool.load(getAssets().openFd("purchase.wav"), 1);
            } catch (IOException ignored) { }
            playTrack(trackIndex);
        }

        private void playTrack(int index) {
            trackIndex = (index + trackResources.length) % trackResources.length;
            prefs.edit().putInt("track_index", trackIndex).apply();
            if (musicPlayer != null) { musicPlayer.setOnCompletionListener(null); musicPlayer.release(); musicPlayer = null; }
            musicReady = false;
            try {
                AssetFileDescriptor file = getResources().openRawResourceFd(trackResources[trackIndex]);
                MediaPlayer player = new MediaPlayer();
                musicPlayer = player;
                player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
                player.setDataSource(file.getFileDescriptor(), file.getStartOffset(), file.getLength());
                file.close();
                player.setVolume(0.42f, 0.42f);
                player.setOnPreparedListener(mp -> { if (musicPlayer == mp) { musicReady = true; if (audioEnabled && hostResumed) mp.start(); invalidate(); } });
                player.setOnCompletionListener(mp -> { if (musicPlayer == mp) playTrack(trackIndex + 1); });
                player.prepareAsync();
            } catch (IOException | IllegalStateException ignored) { musicReady = false; }
            invalidate();
        }

        private void toggleAudio() {
            audioEnabled = !audioEnabled;
            prefs.edit().putBoolean("audio_enabled", audioEnabled).apply();
            if (musicPlayer != null && musicReady) {
                if (audioEnabled && hostResumed && !musicPlayer.isPlaying()) musicPlayer.start();
                else if (!audioEnabled && musicPlayer.isPlaying()) musicPlayer.pause();
            }
            invalidate();
        }

        private void play(int id) {
            if (audioEnabled && soundPool != null && id != 0) soundPool.play(id, 0.85f, 0.85f, 1, 0, 1f);
        }

        private void updateGame() {
            frameNo++;
            if (!gameStarted || gameOver || gameWon || shopOpen || settingsOpen || paused) return;
            if (invulnerability > 0) invulnerability--;
            float oldY = marioY;
            if (left) marioX -= 5; if (right) marioX += 5;
            marioX = Math.max(0, Math.min(770, marioX));
            velY += 0.7f; marioY += velY; onGround = false;
            RectF mr = new RectF(marioX,marioY,marioX+30,marioY+40);
            if (velY >= 0) for (RectF platform : platforms) {
                if (mr.right > platform.left && mr.left < platform.right && oldY + 40 <= platform.top + 10 && marioY + 40 >= platform.top) {
                    marioY = platform.top - 40; velY = 0; onGround = true; mr.offsetTo(marioX,marioY); break;
                }
            }
            if (marioY > H) loseLife();
            for (Iterator<RectF> it = coins.iterator(); it.hasNext();) {
                if (RectF.intersects(mr,it.next())) {
                    it.remove(); score += 100; wallet++; prefs.edit().putInt("wallet", wallet).apply(); play(coinSfx);
                }
            }
            for(Iterator<RectF> it=shots.iterator();it.hasNext();) { RectF s=it.next(); s.offset(8,0); if(s.left>W){it.remove();continue;} boolean hitBrick=false; for(Iterator<RectF> bi=bricks.iterator();bi.hasNext();) if(RectF.intersects(s,bi.next())){bi.remove();score+=25;it.remove();hitBrick=true;break;} if(hitBrick)continue; for(int i=enemies.size()-1;i>=0;i--) if(RectF.intersects(s,enemies.get(i))){ enemies.remove(i); enemyDirs.remove(i); score+=200; it.remove(); play(stompSfx); break; } }
            if(shieldUntil>frameNo) invulnerability=Math.max(invulnerability,2);
            for (int i=enemies.size()-1;i>=0;i--) {
                RectF e = enemies.get(i); float d = enemyDirs.get(i); e.offset(d,0);
                if (e.left < 20 || e.right > 750 || (e.left > 310 && e.left < 420)) enemyDirs.set(i,-d);
                if (RectF.intersects(mr,e)) {
                    if (velY > 0 && oldY + 40 <= e.top + 12) {
                        enemies.remove(i); enemyDirs.remove(i); velY = -10; score += 200; play(stompSfx);
                    } else if (invulnerability == 0) loseLife();
                }
            }
            if (RectF.intersects(mr,flag)) { gameWon = true; int best=Math.max(prefs.getInt("max_stage",0),Math.min(9,selectedStage+1)); prefs.edit().putInt("max_stage",best).apply(); }
        }

        private void fireWeapon(){
            if(weapon==0 && fireAmmo>0){fireAmmo--; shots.add(new RectF(marioX+30,marioY+15,marioX+48,marioY+31));}
            else if(weapon==1 && boomerangAmmo>0){boomerangAmmo--; shots.add(new RectF(marioX+30,marioY+10,marioX+53,marioY+30));}
            else if(weapon==2 && shieldCharges>0){shieldCharges--; shieldUntil=frameNo+600; invulnerability=600;}
            else {shopMessage="Do'kondan kuchaytirgich oling."; shopOpen=true;}
            prefs.edit().putInt("fire_ammo",fireAmmo).putInt("boomerang_ammo",boomerangAmmo).putInt("shield_charges",shieldCharges).apply();
        }
        private void loseLife() {
            lives--; play(stompSfx);
            if (lives <= 0) { gameOver = true; return; }
            marioX = 60; marioY = 290; velY = 0; invulnerability = 95;
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            scale = Math.min(getWidth()/(float)W, getHeight()/(float)H);
            offsetX = (getWidth()-W*scale)/2; offsetY = (getHeight()-H*scale)/2;
            canvas.save(); canvas.translate(offsetX,offsetY); canvas.scale(scale,scale);
            if (!gameStarted) {
                drawScenery(canvas);
                drawMainMenu(canvas);
                if (shopOpen) drawShop(canvas);
                if (settingsOpen) drawSettings(canvas);
                canvas.restore(); return;
            }
            drawScenery(canvas);
            for (RectF platform:platforms) drawPlatform(canvas,platform);
            for (RectF b:bricks) drawBrick(canvas,b);
            for (RectF shot:shots) { p.setShader(new LinearGradient(shot.left,shot.top,shot.right,shot.bottom,0xFFFFF59D,0xFFFF6128,Shader.TileMode.CLAMP)); canvas.drawOval(shot,p); p.setShader(null); }
            for (RectF c:coins) drawCoin(canvas,c);
            for (RectF e:enemies) drawEnemy(canvas,e);
            drawFlag(canvas); drawExplorer(canvas); drawHud(canvas);
            drawButton(canvas, "◀", 30, H-82, 64, 60);
            drawButton(canvas, "▶", 105, H-82, 64, 60);
            drawButton(canvas, "SAKRASH", W-168, H-82, 106, 60);
            drawButton(canvas, "OTISH", W-58, H-82, 52, 60);
            drawButton(canvas, "DO'KON", 626, 12, 94, 38);
            drawButton(canvas, paused ? "DAVOM" : "PAUZA", 724, 12, 68, 38);
            if (shopOpen) drawShop(canvas);
            if (paused) drawPause(canvas);
            if (gameOver || gameWon) drawEndCard(canvas);
            canvas.restore();
        }

        private void drawScenery(Canvas c) {
            Bitmap stage=stageBackgrounds[selectedStage];
            if(stage!=null){
                Rect src=new Rect(0,0,stage.getWidth(),stage.getHeight());
                float sa=stage.getWidth()/(float)stage.getHeight(), ta=W/(float)H;
                if(sa>ta){int crop=(int)(stage.getHeight()*ta);src.left=(stage.getWidth()-crop)/2;src.right=src.left+crop;}
                else {int crop=(int)(stage.getWidth()/ta);src.top=(stage.getHeight()-crop)/2;src.bottom=src.top+crop;}
                c.drawBitmap(stage,src,new Rect(0,0,W,H),p);
                p.setColor(0x33091828);c.drawRect(0,0,W,H,p);
                p.setShader(new LinearGradient(0,H*.62f,0,H,0x00132A40,0xAA102B20,Shader.TileMode.CLAMP));c.drawRect(0,H*.62f,W,H,p);p.setShader(null);
                return;
            }
            if (meadowBackground != null) {
                c.drawBitmap(meadowBackground, new Rect(0,0,meadowBackground.getWidth(),meadowBackground.getHeight()), new Rect(0,0,W,H), p);
                p.setShader(new LinearGradient(0,H*.52f,0,H,0x000B6530,0x55428B28,Shader.TileMode.CLAMP));
                c.drawRect(0,H*.52f,W,H,p); p.setShader(null);
                for (int i=0;i<16;i++) {
                    float x=(i*61+frameNo*(.3f+(i%3)*.08f))%W, y=330+(i*29)%110;
                    p.setColor(i%2==0?0x66FFF7AE:0x66FFFFFF);
                    c.drawCircle(x,y,1.2f+(float)Math.sin(frameNo*.06f+i)*.5f,p);
                }
            } else {
                p.setShader(new LinearGradient(0,0,0,H,Color.rgb(44,132,235),Color.rgb(194,235,255),Shader.TileMode.CLAMP));
                c.drawRect(0,0,W,H,p); p.setShader(null); p.setColor(0xFFFFE88A); c.drawCircle(680,78,34,p);
                drawHill(c,-35,350,270,0xFF74C963); drawHill(c,175,360,235,0xFF56B95B); drawHill(c,410,350,280,0xFF78D16A); drawHill(c,665,360,250,0xFF55B95B);
            }
        }
        private void drawMainMenu(Canvas c) {
            p.setColor(0x990B2440); c.drawRect(0,0,W,H,p);
            p.setShader(new LinearGradient(38,48,756,405,0xF51A3654,0xE80B1B31,Shader.TileMode.CLAMP));
            c.drawRoundRect(28,28,772,422,28,28,p); p.setShader(null);
            p.setColor(0xFF93E8D1); p.setTypeface(Typeface.create("sans-serif-rounded",Typeface.BOLD)); p.setTextSize(14);
            c.drawText("CALIBRI MINI GAMES   •   OFFLINE ADVENTURE",67,67,p);
            p.setColor(Color.WHITE); p.setTextSize(37); c.drawText("SAYYOHNING",65,116,p); c.drawText("YASHIL VODIYSI",65,157,p);
            p.setColor(0xFFBDD1E3); p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL)); p.setTextSize(15);
            c.drawText("Tangalarni yig'ing, do'stona maxluqlardan",67,184,p); c.drawText("sakrang va marraga yetib boring.",67,205,p);
            drawButton(c,"O'YINNI BOSHLASH",68,226,272,56);
            drawButton(c,"SARGUZASHT DO'KONI",68,294,272,50);
            drawButton(c,"SOZLAMALAR",68,356,272,44);
            p.setColor(0xEEFFFFFF); c.drawRoundRect(374,226,742,376,22,22,p);
            p.setColor(0xFF56718A); p.setTextSize(12); p.setTypeface(Typeface.create("sans-serif-rounded",Typeface.BOLD)); c.drawText("SIZNING MUSIQALARINGIZ",398,253,p);
            p.setColor(0xFF193550); p.setTextSize(16); drawFitText(c,trackNames[trackIndex],398,282,320,16,p);
            p.setColor(0xFF71869B); p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL)); p.setTextSize(12);
            c.drawText(audioEnabled ? "Ovoz yoqilgan" : "Ovoz o'chirilgan",398,302,p);
            drawButton(c,"◀",400,318,55,42); drawButton(c,audioEnabled?"Ⅱ":"▶",465,318,72,42); drawButton(c,"▶|",547,318,55,42);
            p.setColor(0xFFBDD1E3); p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL)); p.setTextSize(12);
            c.drawText("Bosqichni tanlang",398,368,p);
            drawButton(c,"◀",398,378,52,34); drawButton(c,stageNames[selectedStage],455,378,238,34); drawButton(c,"▶",698,378,32,34);
            p.setTextSize(11); c.drawText("v1.1  •  2026",670,405,p);
        }

        private void drawFitText(Canvas c,String text,float x,float y,float maxWidth,float size,Paint paint) {
            paint.setTextSize(size); String value=text;
            while (paint.measureText(value)>maxWidth && value.length()>4) value=value.substring(0,value.length()-2)+"…";
            c.drawText(value,x,y,paint);
        }

        private void drawSettings(Canvas c) {
            p.setColor(0xC00B1424); c.drawRect(0,0,W,H,p);
            p.setShader(new LinearGradient(150,70,650,380,0xFFF8FCFF,0xFFD9EBFA,Shader.TileMode.CLAMP)); c.drawRoundRect(112,58,688,392,26,26,p); p.setShader(null);
            p.setColor(0xFF193550); p.setTypeface(Typeface.create("sans-serif-rounded",Typeface.BOLD)); p.setTextSize(28); c.drawText("SOZLAMALAR",154,105,p);
            drawButton(c,"ORTGA",574,73,82,38);
            p.setColor(0xFF59718A); p.setTextSize(15); c.drawText("MUSIQA VA EFFEKTLAR",154,148,p);
            p.setColor(0xFF203B56); p.setTextSize(16); c.drawText("Ovoz",154,192,p);
            drawButton(c,audioEnabled?"YOQILGAN":"O'CHIQ",504,165,142,40);
            p.setColor(0xFF203B56); c.drawText("Ijro qilinayotgan qo'shiq",154,241,p);
            p.setColor(0xFF3E617F); p.setTextSize(14); drawFitText(c,trackNames[trackIndex],154,269,450,14,p);
            drawButton(c,"OLDINGI",154,296,120,42); drawButton(c,"KEYINGI",514,296,132,42);
            p.setColor(0xFF7890A5); p.setTextSize(12); p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
            c.drawText("O'yin internetsiz ishlaydi. Rasmlar yuborganingizdan keyin",154,358,p);
            c.drawText("shu loyihaning rasm resurslariga biriktirib beraman.",154,377,p);
        }

        private void drawPause(Canvas c) {
            p.setColor(0xC0091C32); c.drawRect(0,0,W,H,p);
            p.setColor(0xFFF7FBFF); c.drawRoundRect(245,102,555,350,26,26,p);
            p.setColor(0xFF1C3954); p.setTypeface(Typeface.create("sans-serif-rounded",Typeface.BOLD)); p.setTextSize(30); c.drawText("PAUZA",339,154,p);
            drawButton(c,"DAVOM ETISH",286,185,228,52); drawButton(c,"ASOSIY MENYU",286,254,228,48);
        }

        private void drawHill(Canvas c,float x,float base,float width,int color) {
            Path path=new Path(); path.moveTo(x,base); path.quadTo(x+width*.48f,base-110,x+width,base); path.close(); p.setColor(color); c.drawPath(path,p);
        }
        private void drawPlatform(Canvas c,RectF r) {
            p.setColor(0x440B3A28); c.drawRoundRect(r.left+3,r.top+5,r.right+4,r.bottom+7,5,5,p);
            p.setShader(new LinearGradient(0,r.top,0,r.bottom,0xFFB76B35,0xFF713B2A,Shader.TileMode.CLAMP)); c.drawRoundRect(r.left,r.top+8,r.right,r.bottom,5,5,p); p.setShader(null);
            p.setColor(0xFF4DCB54); c.drawRoundRect(r.left,r.top,r.right,r.top+13,6,6,p);
            p.setColor(0xFFB9F276); c.drawRoundRect(r.left+3,r.top+2,r.right-3,r.top+6,3,3,p);
            p.setColor(0x55783C27); for(float x=r.left+25;x<r.right;x+=42) { c.drawLine(x,r.top+15,x,r.bottom,p); c.drawLine(x-18,r.top+27,x+18,r.top+27,p); }
        }
        private void drawBrick(Canvas c,RectF r){p.setShader(new LinearGradient(0,r.top,0,r.bottom,0xFFE88945,0xFF9B442E,Shader.TileMode.CLAMP));c.drawRoundRect(r,4,4,p);p.setShader(null);p.setColor(0xFF5A3026);c.drawLine(r.left,r.centerY(),r.right,r.centerY(),p);c.drawLine(r.centerX(),r.top,r.centerX(),r.centerY(),p);c.drawLine(r.left+9,r.centerY(),r.left+9,r.bottom,p);}
        private void drawCoin(Canvas c,RectF r) {
            float pulse=(float)Math.sin(frameNo*.12+r.left)*1.5f,cx=r.centerX(),cy=r.centerY();
            p.setColor(0x443C3000); c.drawOval(cx-10,cy+11,cx+10,cy+15,p);
            p.setShader(new LinearGradient(cx-9,cy-10,cx+9,cy+10,0xFFFFF69A,0xFFF2A900,Shader.TileMode.CLAMP)); c.drawOval(cx-9-pulse,cy-10,cx+9+pulse,cy+10,p); p.setShader(null);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); p.setColor(0xFFFFF6C0); c.drawOval(cx-6,cy-7,cx+6,cy+7,p); p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFBE0); c.drawCircle(cx-4,cy-5,2,p);
        }
        private void drawEnemy(Canvas c,RectF e) {
            float bob=(float)Math.sin(frameNo*.12+e.left)*1.2f;
            p.setColor(0x553A2519); c.drawOval(e.left+2,e.bottom-2,e.right-2,e.bottom+5,p);
            p.setShader(new LinearGradient(0,e.top,0,e.bottom,0xFFBD7041,0xFF7E392B,Shader.TileMode.CLAMP)); c.drawRoundRect(e.left,e.top+bob,e.right,e.bottom+bob,13,13,p); p.setShader(null);
            p.setColor(Color.WHITE); c.drawCircle(e.left+10,e.top+14+bob,5,p); c.drawCircle(e.right-10,e.top+14+bob,5,p);
            p.setColor(Color.BLACK); c.drawCircle(e.left+11,e.top+15+bob,2,p); c.drawCircle(e.right-9,e.top+15+bob,2,p);
            p.setColor(0xFF533126); c.drawOval(e.left+2,e.bottom-5,e.left+14,e.bottom+3,p); c.drawOval(e.right-14,e.bottom-5,e.right-2,e.bottom+3,p);
        }
        private void drawFlag(Canvas c) {
            p.setColor(0x66504422); c.drawRoundRect(flag.left-3,flag.top-4,flag.left+3,flag.bottom,3,3,p);
            p.setShader(new LinearGradient(flag.left,flag.top,flag.right,flag.top,0xFFF4F4F4,0xFFB9C4D0,Shader.TileMode.CLAMP)); c.drawRoundRect(flag.left,flag.top,flag.left+7,flag.bottom,3,3,p); p.setShader(null);
            Path pennant=new Path(); pennant.moveTo(flag.left+7,flag.top+5); pennant.lineTo(flag.left+55,flag.top+19); pennant.lineTo(flag.left+7,flag.top+36); pennant.close();
            p.setColor(0xFFE94343); c.drawPath(pennant,p); p.setColor(0xFFFF8880); c.drawLine(flag.left+10,flag.top+10,flag.left+40,flag.top+19,p);
            p.setColor(0xFF9B622E); c.drawRoundRect(flag.left-10,flag.bottom-5,flag.left+18,flag.bottom+3,4,4,p);
        }

        private void drawExplorer(Canvas c) {
            if (invulnerability>0 && (frameNo/5)%2==0) return;
            float x=marioX,y=marioY+(onGround?(float)Math.sin(frameNo*.24)*1.2f:0);
            int coat=goldOutfit?0xFFF6C443:0xFF208C78, trim=goldOutfit?0xFF9A551B:0xFF124D63;
            float step=onGround && (left||right)?(float)Math.sin(frameNo*.35)*2:0;
            p.setColor(0x55332320); c.drawOval(x+1,y+37,x+31,y+44,p);
            // Small backpack, boots and animated legs.
            p.setColor(0xFF795037); c.drawRoundRect(x+1,y+15,x+8,y+29,3,3,p);
            p.setColor(0xFF4B3229); c.drawRoundRect(x+5,y+32+step,x+15,y+39+step,3,3,p); c.drawRoundRect(x+18,y+32-step,x+29,y+39-step,3,3,p);
            p.setShader(new LinearGradient(x,y+19,x,y+34,coat,trim,Shader.TileMode.CLAMP)); c.drawRoundRect(x+6,y+16,x+27,y+34,6,6,p); p.setShader(null);
            p.setColor(0xFFFFD166); c.drawRoundRect(x+7,y+21,x+27,y+25,2,2,p);
            p.setColor(0xFFE7A36A); c.drawRoundRect(x+7,y+5,x+26,y+23,7,7,p);
            p.setColor(0xFF3C261F); c.drawRoundRect(x+9,y+16,x+20,y+20,2,2,p);
            p.setColor(Color.WHITE); c.drawCircle(x+21,y+12,3.2f,p); p.setColor(0xFF172238); c.drawCircle(x+22,y+12,1.6f,p);
            // Teal explorer cap with a bright stitched badge.
            p.setShader(new LinearGradient(x,y,x,y+12,0xFF42C4A0,0xFF126C65,Shader.TileMode.CLAMP)); c.drawRoundRect(x+2,y,x+29,y+10,5,5,p); p.setShader(null);
            p.setColor(0xFFFFD166); c.drawCircle(x+15,y+5,2.4f,p); p.setColor(0xFF8BE0C2); c.drawRoundRect(x+19,y+7,x+32,y+10,2,2,p);
            if (goldOutfit) { p.setColor(0x99FFF2A5); c.drawCircle(x+2,y+5,2,p); c.drawCircle(x+30,y+18,1.8f,p); }
        }

        private void drawHud(Canvas c) {
            p.setColor(0xCC0A2449); c.drawRoundRect(12,10,260,48,15,15,p);
            p.setTypeface(Typeface.create("sans-serif-rounded",Typeface.BOLD)); p.setTextSize(16); p.setColor(Color.WHITE);
            c.drawText("OCHKO "+score+"   TANGA "+wallet+"   ♥ "+lives,25,35,p);
            p.setTextSize(12); p.setColor(Color.WHITE); c.drawText(stageNames[selectedStage]+"  •  "+(weapon==0?"Olov "+fireAmmo:weapon==1?"Bumerang "+boomerangAmmo:weapon==2?"Yulduz "+shieldCharges:"Qurol tanlanmagan"),280,35,p);
        }
        private void drawButton(Canvas c,String text,float x,float y,float w,float h) {
            p.setColor(0x55000000); c.drawRoundRect(x+2,y+4,x+w+2,y+h+4,15,15,p);
            p.setShader(new LinearGradient(x,y,x,y+h,0xEEFFFFFF,0xCC17385A,Shader.TileMode.CLAMP)); c.drawRoundRect(x,y,x+w,y+h,15,15,p); p.setShader(null);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); p.setColor(0xAAFFFFFF); c.drawRoundRect(x+1,y+1,x+w-1,y+h-1,14,14,p); p.setStyle(Paint.Style.FILL);
            p.setTypeface(Typeface.create("sans-serif-rounded",Typeface.BOLD)); p.setColor(Color.WHITE); p.setTextSize(text.length()>5?13:16);
            float tw=p.measureText(text); c.drawText(text,x+(w-tw)/2,y+h/2+6,p);
        }

        private void drawShop(Canvas c) {
            p.setColor(0xB8001025); c.drawRect(0,0,W,H,p);
            p.setShader(new LinearGradient(130,83,670,370,0xFFF8FCFF,0xFFD8EDFF,Shader.TileMode.CLAMP)); c.drawRoundRect(82,65,718,385,26,26,p); p.setShader(null);
            p.setColor(0xFF19395A); p.setTypeface(Typeface.create("sans-serif-rounded",Typeface.BOLD)); p.setTextSize(29); c.drawText("SARGUZASHT DO'KONI",130,109,p);
            p.setTextSize(17); p.setColor(0xFF99610C); c.drawText("Hamyon: "+wallet+" tanga",132,137,p);
            p.setTextSize(12); p.setColor(0xFF69819A); c.drawText("SOTIB OLINGANLAR: "+(jumpBoost?"sakrash botinkasi  ":"")+(goldOutfit?"oltin kiyim":""),370,137,p);
            drawButton(c,"YOPISH",615,78,82,34);
            shopCard(c,96,157,112,180,"JON","♥",bonusLives>=2?"LIMIT":"3 tanga",0xFFE65D62,bonusLives>=2);
            shopCard(c,220,157,112,180,"OLov shar","🔥", "5 tanga",0xFFEF7138,false);
            shopCard(c,344,157,112,180,"Bumerang","↗", "7 tanga",0xFF3D8BDB,false);
            shopCard(c,468,157,112,180,"Yulduz","★", "9 tanga",0xFFE3A82F,false);
            shopCard(c,592,157,112,180,"Botinka","↑",jumpBoost?"OLINGAN":"5 tanga",0xFF42A779,jumpBoost);
            p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD)); p.setTextSize(14); p.setColor(0xFF4D6681); c.drawText(shopMessage,135,365,p);
        }
        private void shopCard(Canvas c,float x,float y,float w,float h,String title,String icon,String cost,int color,boolean owned) {
            p.setColor(0xFFF7FAFD); c.drawRoundRect(x,y,x+w,y+h,18,18,p);
            p.setColor(color); c.drawCircle(x+w/2,y+48,27,p); p.setTypeface(Typeface.create("sans-serif-rounded",Typeface.BOLD)); p.setTextSize(33); p.setColor(Color.WHITE); c.drawText(icon,x+w/2-p.measureText(icon)/2,y+59,p);
            p.setTypeface(Typeface.create("sans-serif-rounded",Typeface.BOLD)); p.setTextSize(13); p.setColor(0xFF243B55); c.drawText(title,x+14,y+96,p);
            p.setTextSize(12); p.setColor(0xFF7A8DA2); c.drawText(cost,x+14,y+119,p);
            drawButton(c,owned?"OLINGAN":"OLISH",x+22,y+132,w-44,36);
        }
        private void buy(int item) {
            int cost=item==0?3:item==1?5:item==2?7:item==3?9:5;
            if(wallet<cost){shopMessage="Tanga yetarli emas. Bosqichda tangalarni yig'ing.";return;}
            if(item==0 && bonusLives>=2){shopMessage="Qo'shimcha jonlar chegarasi.";return;}
            if(item==4 && jumpBoost){shopMessage="Sakrash botinkasi allaqachon bor.";return;}
            wallet-=cost;
            if(item==0){bonusLives++;lives=Math.min(5,lives+1);shopMessage="Qo'shimcha jon olindi!";}
            if(item==1){fireAmmo+=8;weapon=0;shopMessage="Olov shari: 8 ta o'q! G'isht va maxluqlarga tekkizing.";}
            if(item==2){boomerangAmmo+=6;weapon=1;shopMessage="Bumerang: 6 ta zarba. Uzoqroqqa boradi!";}
            if(item==3){shieldCharges+=1;weapon=2;shopMessage="Yulduz qalqoni: OTISH tugmasida faollashadi.";}
            if(item==4){jumpBoost=true;shopMessage="Baland sakrash botinkasi olindi!";}
            prefs.edit().putInt("wallet",wallet).putInt("bonus_lives",bonusLives).putBoolean("jump_boost",jumpBoost).putBoolean("gold_outfit",goldOutfit).putInt("fire_ammo",fireAmmo).putInt("boomerang_ammo",boomerangAmmo).putInt("shield_charges",shieldCharges).apply();
            play(purchaseSfx);
        }
        private void drawEndCard(Canvas c) {
            p.setColor(0xB8051B34); c.drawRect(0,0,W,H,p);
            p.setColor(0xFFF8FAFF); c.drawRoundRect(165,96,635,360,25,25,p);
            p.setColor(gameWon?0xFF15965A:0xFFD54343); p.setTypeface(Typeface.create("sans-serif-rounded",Typeface.BOLD)); p.setTextSize(34);
            String msg=gameWon?"G'ALABA!":"O'YIN TUGADI"; c.drawText(msg,245,153,p);
            p.setColor(0xFF263B59); p.setTextSize(18); c.drawText("Ochko: "+score+"   •   Tanga: "+wallet,245,190,p);
            drawButton(c,"QAYTA O'YNASH",222,222,356,48); drawButton(c,"ASOSIY MENYU",222,284,356,44);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float x=(e.getX()-offsetX)/scale, y=(e.getY()-offsetY)/scale;
            if (e.getAction()==MotionEvent.ACTION_DOWN) {
                if (!gameStarted) {
                    if (settingsOpen) {
                        if (x>560 && x<670 && y<125) settingsOpen=false;
                        else if (x>480 && x<660 && y>155 && y<215) toggleAudio();
                        else if (y>285 && y<350) { if (x<320) playTrack(trackIndex-1); else if (x>480) playTrack(trackIndex+1); }
                        invalidate(); return true;
                    }
                    if (shopOpen) {
                        if (x>605 && x<710 && y>70 && y<125) shopOpen=false;
                        else if (y>275 && y<340) {
                            if (x<210) buy(0); else if (x<335) buy(1); else if (x<460) buy(2); else if (x<585) buy(3); else buy(4);
                        }
                        invalidate(); return true;
                    }
                    if (x>65 && x<345 && y>215 && y<285) { resetGame(); gameStarted=true; }
                    else if (x>65 && x<345 && y>286 && y<350) { shopOpen=true; shopMessage="Tangalarni yig'ing va foydali buyumlarni oling."; }
                    else if (x>65 && x<345 && y>350 && y<410) settingsOpen=true;
                    else if (x>390 && x<462 && y>310 && y<370) playTrack(trackIndex-1);
                    else if (x>462 && x<540 && y>310 && y<370) toggleAudio();
                    else if (x>540 && x<620 && y>310 && y<370) playTrack(trackIndex+1);
                    else if(y>376 && y<420 && x>390){ if(x<455) selectedStage=(selectedStage+9)%10; else if(x>690) selectedStage=(selectedStage+1)%10; else selectedStage=(selectedStage+1)%10; prefs.edit().putInt("stage",selectedStage).apply(); }
                    invalidate(); return true;
                }
                if (gameOver || gameWon) {
                    if (y>215 && y<276) { resetGame(); }
                    else if (y>278 && y<340) { gameStarted=false; gameOver=false; gameWon=false; paused=false; }
                    invalidate(); return true;
                }
                if (shopOpen) {
                    if (x>605 && x<710 && y>70 && y<125) shopOpen=false;
                    else if (y>275 && y<340) {
                        if (x<210) buy(0); else if (x<335) buy(1); else if (x<460) buy(2); else if (x<585) buy(3); else buy(4);
                    }
                    invalidate(); return true;
                }
                if (paused) {
                    if (x>275 && x<525 && y>175 && y<245) paused=false;
                    else if (x>275 && x<525 && y>248 && y<315) { paused=false; gameStarted=false; }
                    invalidate(); return true;
                }
                if (x>620 && x<722 && y<60) { shopOpen=true; left=right=false; invalidate(); return true; }
                if (x>720 && y<60) { paused=true; left=right=false; invalidate(); return true; }
                if (x>W-66 && y>H-105) { fireWeapon(); invalidate(); return true; }
                if (x>W-180 && y>H-105 && onGround) { velY=jumpBoost?-17:-14; onGround=false; jump=true; play(jumpSfx); }
            }
            if (e.getAction()==MotionEvent.ACTION_UP && jump) jump=false;
            left=right=false;
            if (e.getAction()!=MotionEvent.ACTION_UP) { left=x<95 && y>H-115; right=x>=95 && x<185 && y>H-115; }
            return true;
        }
    }
}
