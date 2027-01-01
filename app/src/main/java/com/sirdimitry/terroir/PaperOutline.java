package com.sirdimitry.terroir;

import android.content.Context;
import android.graphics.*;
import java.util.*;

/** Editable proposal only. Text detector coordinates score surfaces, never supply pixels. */
final class PaperOutline {
    final float[] corners;
    final boolean oval;
    final double score;
    float topArc,bottomArc;
    PaperOutline(float[] p,boolean ellipse,double confidence){corners=p;oval=ellipse;score=confidence;}

    static PaperOutline detect(Context c,Bitmap src,float tx,float ty){
        List<PaddleOcr.Box> text=null;
        float scale=Math.min(1,448f/Math.max(src.getWidth(),src.getHeight()));
        int w=Math.round(scale*src.getWidth()),h=Math.round(scale*src.getHeight()),n=w*h;
        if(Math.min(w,h)<40)return null;
        Bitmap small=Bitmap.createScaledBitmap(src,w,h,true);
        int[] rgb=new int[n],queue=new int[n],seen=new int[n];
        small.getPixels(rgb,0,w,0,0,w,h);
        if(small!=src)small.recycle();
        PaperOutline best=null;
        int[] moves={1,-1,w,-w};
        for(int threshold:new int[]{9,14,27,45}){
            Arrays.fill(seen,0);
            for(int start=0;start<n;start++){
                if(seen[start]!=0)continue;
                int id=start+1,count=1;
                queue[0]=start;seen[start]=id;
                boolean partial=false;
                for(int at=0;at<count;at++){
                    int i=queue[at],x=i%w,y=i/w;
                    if(x<2||x>=w-2||y<2||y>=h-2)partial=true;
                    for(int step:moves){
                        int k=i+step;
                        if(k<0||k>=n||seen[k]!=0||step==1&&x==w-1||step==-1&&x==0)continue;
                        if(diff(rgb[i],rgb[k])<=threshold){seen[k]=id;queue[count++]=k;}
                    }
                }
                if(partial||count<n*.005||count>n*.78)continue;
                // Reduce to the convex envelope so ink and small reflections cannot punch holes.
                int[] left=new int[h],right=new int[h];Arrays.fill(left,w);
                for(int i=0;i<count;i++){
                    int y=queue[i]/w,x=queue[i]%w;
                    left[y]=Math.min(left[y],x);right[y]=Math.max(right[y],x);
                }
                ArrayList<PointF> pts=new ArrayList<>();
                for(int y=0;y<h;y++)if(left[y]<w){
                    pts.add(new PointF(left[y]+.5f,y+.5f));pts.add(new PointF(right[y]+.5f,y+.5f));
                }
                ArrayList<PointF> hull=hull(pts);
                if(hull.size()<4)continue;
                float area=area(hull);
                if(area<.025*n||area>.8*n||count<.065*area)continue;
                float[] box=oriented(hull);
                float fill=area/(float)(LabelProcessor.edge(box,0,2)*LabelProcessor.edge(box,2,4));
                // Remove vertices in order of least lost area to retain perspective.
                while(hull.size()>4){
                    int index=0,m=hull.size();float least=Float.MAX_VALUE;
                    for(int i=0;i<m;i++){
                        float loss=Math.abs(cross(hull.get((i+m-1)%m),hull.get(i),hull.get((i+1)%m)));
                        if(loss<least){least=loss;index=i;}
                    }
                    hull.remove(index);
                }
                float retained=area(hull)/area;
                boolean oval=retained<.75;
                if(oval?(fill<.72||fill>.85):retained<.91)continue;
                if(!oval)for(int i=0;i<4;i++){box[2*i]=hull.get(i).x;box[2*i+1]=hull.get(i).y;}
                int origin=0;
                for(int i=2;i<8;i+=2)if(box[i]+box[i+1]<box[origin]+box[origin+1])origin=i;
                float[] p=new float[8];for(int i=0;i<8;i++)p[i]=box[(origin+i)%8];
                double aspect=LabelProcessor.edge(p,0,2)/LabelProcessor.edge(p,2,4);
                if(aspect<.34||aspect>3.1)continue;
                Matrix projection=new Matrix(),inverse=new Matrix();
                if(!projection.setPolyToPoly(new float[]{0,0,1,0,1,1,0,1},0,p,0,4)||!projection.invert(inverse))continue;
                if(tx>=0&&!inside(inverse,tx*w,ty*h,oval))continue;
                int ink=0,rows=0;
                float[] v=new float[2];
                for(int y=1;y<32;y++){
                    int hits=0,prev=0;
                    for(int x=1;x<40;x++){
                        float u=x/40f,b=y/32f;
                        if(oval&&sq(u-.5f)+sq(b-.5f)>.19)continue;
                        v[0]=u;v[1]=b;projection.mapPoints(v);
                        int pixel=rgb[Math.max(0,Math.min(n-1,(int)v[1]*w+(int)v[0]))];
                        if(prev!=0&&diff(prev,pixel)>38)hits++;
                        prev=pixel;
                    }
                    if(hits>=3)rows++;
                    ink+=hits;
                }
                if(rows<2||ink<14)continue;
                // A frame printed on the paper can isolate a thin outer strip.
                // Accept that strip only if it follows the perimeter almost continuously.
                boolean strip=count<.36*area;
                int supported=0,gap=0,firstGap=0,longestGap=0;
                for(int i=0;i<80;i++){
                    double a=i*Math.PI/40,dx=Math.cos(a),dy=Math.sin(a);
                    double d=oval?1:Math.max(Math.abs(dx),Math.abs(dy));
                    for(int k=0;k<2;k++){
                        double radius=(k==0?(strip?.49:.474):.535)/d;
                        v[0]=(float)(.5+radius*dx);v[1]=(float)(.5+radius*dy);projection.mapPoints(v);
                        int xx=(int)v[0],yy=(int)v[1];
                        boolean hit=xx>=0&&xx<w&&yy>=0&&yy<h&&(seen[yy*w+xx]==id)==(k==0);
                        if(hit)supported++;
                        if(k==0){
                            gap=hit?0:gap+1;
                            if(gap==i+1)firstGap=gap;
                            longestGap=Math.max(gap,longestGap);
                        }
                    }
                }
                if(supported<(strip?148:128)||Math.max(longestGap,gap+firstGap)>7)continue;
                for(int i=0;i<8;i++)p[i]/=i%2==0?w:h;
                if(!LabelProcessor.valid(p))continue;
                int lines=0;
                if(tx<0){
                    if(text==null){
                        text=Collections.emptyList();
                        if(c!=null)try{text=PaddleOcr.layout(c,src);}
                        catch(Exception|LinkageError ex){Diagnostics.error("ocr",ex);}
                    }
                    for(PaddleOcr.Box line:text)
                        if(inside(inverse,line.x()*w/src.getWidth(),line.y()*h/src.getHeight(),oval))lines++;
                    if(lines==0&&rows<4)continue;
                }
                double score=Math.min(5,lines)*9+supported*.35+Math.min(10,rows)+65*area/n;
                if(best==null||score>best.score)best=new PaperOutline(p,oval,score);
            }
        }
        if(best!=null&&!best.oval)recoverMargin(best.corners,rgb,w,h);
        if(best!=null)return best;
        PaperOutline curved=curvedPaper(rgb,w,h,seen,queue,moves);
        if(curved==null)return null;
        float[] p=curved.corners;
        if(tx>=0)return tx>p[0]&&tx<p[2]&&ty>p[1]&&ty<p[5]?curved:null;
        if(c==null)return null;
        if(text==null)try{text=PaddleOcr.layout(c,src);}catch(Exception|LinkageError ex){return null;}
        int lines=0;
        for(PaddleOcr.Box b:text){
            float x=b.x()/src.getWidth(),y=b.y()/src.getHeight();
            if(x>p[0]&&x<p[2]&&y>p[1]&&y<p[5])lines++;
        }
        return lines>=2?curved:null;
    }

    // Only for tall pale wraps with two convex ends. A printed foil stripe can
    // disconnect the bottom margin, so test all paper pixels at the ends.
    private static PaperOutline curvedPaper(int[] rgb,int w,int h,int[] seen,int[] queue,int[] moves){
        int n=w*h;
        for(int i=0;i<n;i++){
            int r=Color.red(rgb[i]),g=Color.green(rgb[i]),b=Color.blue(rgb[i]);
            seen[i]=b>99&&g>120&&r>135&&r-b<79&&b-r<45?-1:0;
        }
        for(int i=0;i<n;i++){
            if(seen[i]!=-1)continue;
            int id=i+1,count=1,min=h,max=0;
            queue[0]=i;seen[i]=id;
            for(int at=0;at<count;at++){
                int k=queue[at],y=k/w;
                min=Math.min(min,y);max=Math.max(max,y);
                for(int d:moves){
                    int next=k+d;
                    if(next<0||next>=n||seen[next]!=-1||Math.abs(k%w-next%w)>1)continue;
                    seen[next]=id;queue[count++]=next;
                }
            }
            int height=max-min;
            if(count<n*.05||height<h*.25||min<3||max>h-4)continue;
            int[] left=new int[h],right=new int[h];Arrays.fill(left,w);
            for(int k=0;k<count;k++){
                int y=queue[k]/w,x=queue[k]%w;
                left[y]=Math.min(left[y],x);right[y]=Math.max(right[y],x);
            }
            float[] a=side(left,min,height),b=side(right,min,height);
            float width=b[0]-a[0];
            if(width<32||height<1.45*width||height>3.4*width||count<.58*width*height)continue;
            int gaps=0;
            for(int y=min+height/5;y<max-height/5;y++){
                if(Math.abs(left[y]-at(a,y))>3||Math.abs(right[y]-at(b,y))>3)gaps++;
            }
            if(gaps>height*.04)continue;
            int[] top=new int[41],bottom=new int[41];
            for(int k=0;k<41;k++){
                float u=.04f+.92f*k/40;
                top[k]=h;
                for(int y=min;y<=Math.min(h-1,max+height/10);y++){
                    int x=Math.round(at(a,y)*(1-u)+at(b,y)*u);
                    if(x<1||x>=w-1||seen[y*w+x]==0)continue;
                    top[k]=Math.min(top[k],y);bottom[k]=y;
                }
            }
            int[] upper=fit(top,1,width),lower=fit(bottom,-1,width);
            if(upper==null||lower==null)continue;
            float t=upper[0]+1.5f,d=lower[0]-.5f;
            if(t<3||d>h-3||d-t<height*.78)continue;
            float[] q={(at(a,t)+2)/w,t/h,(at(b,t)-1)/w,t/h,(at(b,d)-1)/w,d/h,(at(a,d)+2)/w,d/h};
            if(!LabelProcessor.valid(q))continue;
            PaperOutline wrap=new PaperOutline(q,false,0);
            wrap.topArc=upper[1]/(d-t);wrap.bottomArc=lower[1]/(d-t);
            return wrap;
        }
        return null;
    }
    private static float[] side(int[] edge,int y,int height){
        int span=height/2;
        float lo=0,hi=0;
        for(int i=-5;i<=5;i++){lo+=edge[y+height/4+i];hi+=edge[y+height/4+span+i];}
        float slope=(hi-lo)/(11*span);
        return new float[]{lo/11-slope*(y+height/4),slope};
    }
    private static float at(float[] side,float y){return side[0]+side[1]*y;}
    static float bend(float u){
        float x=(u-.5f)*1.94f;
        return 1-(float)Math.sqrt(Math.max(0,1-x*x));
    }
    private static int[] fit(int[] ends,int sign,float width){
        int best=0;int[] result=null;
        float[] offset=new float[41];
        for(int amplitude=0;amplitude<=width*.36;amplitude++){
            for(int i=0;i<41;i++)offset[i]=ends[i]-sign*amplitude*bend(.04f+.92f*i/40);
            Arrays.sort(offset);
            int center=Math.round(offset[20]),score=0,hits=0;
            for(float v:offset){
                if(Math.abs(v-center)<2.2)hits++;
                score+=Math.max(0,5-Math.round(2*Math.abs(v-center)));
            }
            if(hits>=29&&score>best){best=score;result=new int[]{center,amplitude};}
        }
        return result!=null&&result[1]>=width*.06?result:null;
    }
    // A printed rule can split paper into an interior and four disconnected strips.
    // Expand only if all four sides return to the same paper colour after the rule
    // and end at a second, nearly parallel boundary. Stay inside that boundary.
    private static void recoverMargin(float[] corners,int[] rgb,int w,int h){
        float[] p=corners.clone(),v=new float[2];
        for(int i=0;i<8;i++)p[i]*=i%2==0?w:h;
        Matrix m=new Matrix();
        if(!m.setPolyToPoly(new float[]{0,0,1,0,1,1,0,1},0,p,0,4))return;
        float[] margin=new float[4];
        for(int side=0;side<4;side++){
            float[] ends=new float[19];int count=0;
            for(int i=1;i<=19;i++){
                float u=i*.05f;
                int base=0;boolean rule=false,paper=false;
                for(int k=-4;k<=19;k++){
                    float d=k*.005f;
                    v[0]=side==1?1+d:side==3?-d:u;
                    v[1]=side==0?-d:side==2?1+d:u;
                    m.mapPoints(v);
                    int x=(int)v[0],y=(int)v[1];
                    if(x<0||x>=w||y<0||y>=h)break;
                    int pixel=rgb[y*w+x];
                    if(k==-4)base=pixel;
                    int change=diff(pixel,base);
                    if(k<=5&&change>36)rule=true;
                    if(rule&&k>2&&change<=20)paper=true;
                    if(paper&&change>32){
                        if(k>=6)ends[count++]=d;
                        break;
                    }
                }
            }
            if(count<12)return;
            Arrays.sort(ends,0,count);
            if(ends[count*3/4]-ends[count/4]>.02)return;
            margin[side]=ends[count/4]-.012f;
        }
        float l=-margin[3],top=-margin[0],r=1+margin[1],b=1+margin[2];
        float[] outer={l,top,r,top,r,b,l,b};
        m.mapPoints(outer);
        for(int i=0;i<8;i++)outer[i]/=i%2==0?w:h;
        if(LabelProcessor.valid(outer))System.arraycopy(outer,0,corners,0,8);
    }
    private static int diff(int a,int b){
        return Math.max(Math.abs(Color.red(a)-Color.red(b)),
            Math.max(Math.abs(Color.green(a)-Color.green(b)),Math.abs(Color.blue(a)-Color.blue(b))));
    }
    private static float sq(float x){return x*x;}
    private static boolean inside(Matrix m,float x,float y,boolean oval){
        float[] p={x,y};m.mapPoints(p);
        return oval?sq(p[0]-.5f)+sq(p[1]-.5f)<.25:p[0]>0&&p[0]<1&&p[1]>0&&p[1]<1;
    }
    private static float cross(PointF a,PointF b,PointF c){return (b.x-a.x)*(c.y-a.y)-(b.y-a.y)*(c.x-a.x);}
    private static float area(List<PointF> ps){
        float sum=0;
        for(int i=2;i<ps.size();i++)sum+=cross(ps.get(0),ps.get(i-1),ps.get(i));
        return Math.abs(sum)*.5f;
    }
    private static ArrayList<PointF> hull(ArrayList<PointF> ps){
        ps.sort((a,b)->a.x==b.x?Float.compare(a.y,b.y):Float.compare(a.x,b.x));
        ArrayList<PointF> h=new ArrayList<>();
        for(int side=0;side<2;side++){
            int min=h.size();
            for(PointF p:ps){
                while(h.size()>=min+2&&cross(h.get(h.size()-2),h.get(h.size()-1),p)<=0)h.remove(h.size()-1);
                h.add(p);
            }
            h.remove(h.size()-1);Collections.reverse(ps);
        }
        return h;
    }
    private static float[] oriented(List<PointF> ps){
        double best=Double.MAX_VALUE;float[] corners=new float[8];
        for(int i=0;i<ps.size();i++){
            PointF a=ps.get(i),b=ps.get((i+1)%ps.size());
            double theta=Math.atan2(b.y-a.y,b.x-a.x),c=Math.cos(theta),s=Math.sin(theta);
            double lo=1e6,hi=-1e6,top=1e6,bottom=-1e6;
            for(PointF p:ps){
                double x=p.x*c+p.y*s,y=p.y*c-p.x*s;
                lo=Math.min(lo,x);hi=Math.max(hi,x);top=Math.min(top,y);bottom=Math.max(bottom,y);
            }
            double area=(hi-lo)*(bottom-top);
            if(area>=best)continue;
            best=area;
            for(int n=0;n<4;n++){
                double x=n==0||n==3?lo:hi,y=n<2?top:bottom;
                corners[n*2]=(float)(x*c-y*s);corners[n*2+1]=(float)(x*s+y*c);
            }
        }
        return corners;
    }
}
