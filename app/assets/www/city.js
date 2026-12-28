// The city behind the menus: drawn once, in code. Only the rain moves, at a low rate and only where it can be seen, and it can be turned off.
(function(){
  const c=document.getElementById('city'),r=document.getElementById('rain'),x=c.getContext('2d'),y=r.getContext('2d');let W,H,drops=[],timer=0,on=true,seen=true;
  function rnd(s){return()=>(s=Math.imul(s^s>>>15,1|s)+0x6D2B79F5|0,((s^s>>>14)>>>0)/4294967296)}
  function paint(){
    const d=Math.min(devicePixelRatio||1,1.5);W=innerWidth;H=innerHeight;c.width=W*d;c.height=H*d;x.setTransform(d,0,0,d,0,0);r.width=W;r.height=H;const R=rnd(1984),hz=H*.56;
    let g=x.createLinearGradient(0,0,0,H);g.addColorStop(0,'#06252c');g.addColorStop(.12,'#1c3f3f');g.addColorStop(.27,'#8a4a22');g.addColorStop(.42,'#d9762a');g.addColorStop(.56,'#f0963c');g.addColorStop(.6,'#2b1a14');g.addColorStop(1,'#050e11');x.fillStyle=g;x.fillRect(0,0,W,H);
    g=x.createRadialGradient(W*.68,hz,0,W*.68,hz,Math.max(W,H)*.6);g.addColorStop(0,'#ffb25a88');g.addColorStop(.35,'#d8641f33');g.addColorStop(1,'#0000');x.fillStyle=g;x.fillRect(0,0,W,H);
    // far to near: towers lose the haze and gain windows
    [['#a3582a',.42,.12,0],['#5a3622',.40,.17,.10],['#0d262c',.36,.22,.34]].forEach(([col,top,w,win],k)=>{let px=-20;while(px<W+20){const bw=W*w*(.45+R()*.8)*(W>H?.5:1),bh=H*(top*.5+R()*top*.55),t=hz-bh+k*H*.02;x.fillStyle=col;x.beginPath();const lean=bw*(R()<.35?.24:.05);x.moveTo(px,hz+H*.4);x.lineTo(px,t+bh*.35);x.lineTo(px+lean,t);x.lineTo(px+bw-lean,t);x.lineTo(px+bw,t+bh*.3);x.lineTo(px+bw,hz+H*.4);x.fill();if(R()<.5)x.fillRect(px+bw/2-1,t-H*.04,2,H*.05);
        if(win)for(let a=px+7;a<px+bw-7;a+=6)for(let b=t+bh*.36;b<hz+H*.03;b+=9)if(R()<win*.42){x.fillStyle=R()<.8?'#ffb46a':'#7fe9e2';x.globalAlpha=.16+R()*.5;x.fillRect(a,b,2.4,3.6);x.globalAlpha=1}px+=bw*(.72+R()*.4)}if(k<2){g=x.createLinearGradient(0,H*.1,0,hz);g.addColorStop(0,'#c0662a00');g.addColorStop(1,k?'#c0662a55':'#e88a3a77');x.fillStyle=g;x.fillRect(0,0,W,hz+H*.05)}});
    // searchlight, then the wet street with stretched reflections
    x.save();x.globalCompositeOperation='screen';g=x.createLinearGradient(W*.1,0,W*.5,hz);g.addColorStop(0,'#9ff0ea00');g.addColorStop(1,'#9ff0ea22');x.fillStyle=g;x.beginPath();x.moveTo(W*.42,hz);x.lineTo(W*.02,0);x.lineTo(W*.17,0);x.fill();x.restore();
    g=x.createLinearGradient(0,hz-H*.02,0,H);g.addColorStop(0,'#081a1f00');g.addColorStop(.16,'#06161a');g.addColorStop(1,'#040d10');x.fillStyle=g;x.fillRect(0,hz-H*.02,W,H);
    for(let i=0;i<26;i++){const px=R()*W,h=H*(.06+R()*.22),q=['#ff9a3c','#58e6df','#ff4f7b'][R()*3|0];g=x.createLinearGradient(0,hz+H*.05,0,hz+H*.05+h);g.addColorStop(0,q+'00');g.addColorStop(.22,q+'3a');g.addColorStop(1,q+'00');x.fillStyle=g;x.fillRect(px,hz+H*.05,3+R()*11,h)}
    x.fillStyle='#05121659';x.fillRect(0,0,W,H);
    drops=[];for(let i=0;i<Math.min(90,W/7);i++)drops.push([Math.random()*W,Math.random()*H,8+Math.random()*18,9+Math.random()*13]);tick(true)}
  function tick(once){y.clearRect(0,0,W,H);if(!on)return;y.strokeStyle='#cfeeea';y.lineWidth=1;for(const d of drops){y.globalAlpha=.05+d[2]/170;y.beginPath();y.moveTo(d[0],d[1]);y.lineTo(d[0]-d[2]*.16,d[1]+d[2]);y.stroke();if(!once){d[1]+=d[3];d[0]-=d[3]*.16;if(d[1]>H){d[1]=-20;d[0]=Math.random()*(W+60)}}}}
  function run(){clearInterval(timer);if(on&&seen&&!document.hidden&&!matchMedia('(prefers-reduced-motion:reduce)').matches)timer=setInterval(tick,42);else tick(true)}
  window.city={rain(v){on=v;run()},seen(v){if(v!==seen){seen=v;run()}}};addEventListener('resize',paint);document.addEventListener('visibilitychange',run);paint();run()
})();
