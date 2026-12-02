/* Independently authored guest-FDT compatibility experiment; MIT. */
typedef unsigned char u8;
typedef unsigned int u32;
static u32 be(const u8 *p) { return (u32)p[0]<<24|(u32)p[1]<<16|(u32)p[2]<<8|p[3]; }
static int eq(const u8 *p,u32 n,const char *s) {
 u32 i=0;while(i<n && s[i] && p[i]==(u8)s[i])i++;
 return i<n && !s[i] && !p[i];
}
static void ch(u8 c) {
#ifndef P5_HOST_TEST
 *(volatile u8 *)0x3f8=c;
#else
 (void)c;
#endif
}
static void str(const char *s) { while(*s)ch((u8)*s++); }
static void txt(const u8 *s,u32 n) { for(u32 i=0;i<n && s[i];i++)ch(s[i]>=32 && s[i]<127?s[i]:'.'); }
static void hex(u32 v) { for(int i=28;i>=0;i-=4)ch("0123456789ABCDEF"[(v>>i)&15]); }
static void cells(const u8 *p,u32 n) {
 for(u32 i=0;i+4<=n && i<224;i+=4){if(i)ch(',');hex(be(p+i));}
 if(n>224)str(",...");
 str("\r\n");
}
struct node { const u8 *name,*ranges,*reg,*bus;u32 namelen,rlen,reglen,buslen,compat,ac,sc,seen; };
/* Full structural validation precedes the one allowed DTB write. */
int uavf_fix_fdt(void *blob) {
 u8 *b=blob,*candidate=0;struct node nodes[32];
 u32 total,off,sz,stroff,strsz,pos,end,depth=0,matches=0,hosts=0;
 if(!b || be(b)!=0xd00dfeed)return -1;
 total=be(b+4);if(total<40 || total>1048576 || be(b+20)<17)return -1;
 off=be(b+8);stroff=be(b+12);strsz=be(b+32);sz=be(b+36);
 if(off<40 || (off&3) || off>total || sz>total-off || stroff>total || strsz>total-stroff)return -1;
 end=off+sz;pos=off;str("UAVF_FDT_PCI_DIAG version=5 total=");hex(total);str("\r\n");
 while(pos<=end && end-pos>=4) {
  u32 tok=be(b+pos);pos+=4;
  if(tok==1) {
   u32 start=pos;while(pos<end && b[pos])pos++;
   if(pos==end || depth==32 || pos+1>0xfffffffcU)return -1;
   struct node *n=&nodes[depth++];n->name=b+start;n->namelen=pos-start;
   n->ranges=n->reg=n->bus=0;n->rlen=n->reglen=n->buslen=n->compat=n->ac=n->sc=n->seen=0;
   pos=(pos+4)&~3U;if(pos>end)return -1;
  } else if(tok==2) {
   if(!depth)return -1;
   struct node *n=&nodes[depth-1];
   if(n->compat || (n->namelen>=3 && n->name[0]=='p' && n->name[1]=='c' && n->name[2]=='i')) {
    hosts++;str("UAVF_FDT_PCI_NODE path=");
    for(u32 i=1;i<depth;i++){ch('/');txt(nodes[i].name,nodes[i].namelen);}str(" compatible=");
    str(n->compat==1?"pci-host-cam-generic":n->compat==2?"pci-host-ecam-generic":n->compat==3?"cam+ecam":"other-or-absent");
    str(" cells=");hex(n->ac);ch('/');hex(n->sc);str(" parent-ac=");hex(depth>1?nodes[depth-2].ac:0);str("\r\n");
    str("UAVF_FDT_PCI_REG ");if(n->reg)cells(n->reg,n->reglen);else str("absent\r\n");
    str("UAVF_FDT_PCI_RANGES ");if(n->ranges)cells(n->ranges,n->rlen);else str("absent\r\n");
    /* Do not infer that CAM and ECAM have interchangeable config-space access. */
    u32 layout=n->compat && n->ac==3 && n->sc==2 && depth>1 && nodes[depth-2].ac==2;
    u32 reg=n->reg && n->reglen==16 && be(n->reg)==0 && be(n->reg+4)==0x2e000000 && be(n->reg+8)==0 && be(n->reg+12)==0x01000000;
    u32 bus=n->bus && n->buslen==8 && be(n->bus)==0 && be(n->bus+4)==0;
    str("UAVF_FDT_PCI_GATES layout=");hex(layout?1:0);str(" reg=");hex(reg?1:0);str(" bus=");hex(bus?1:0);str("\r\n");
    if(layout && reg && bus && n->ranges && n->rlen && n->rlen%28==0) {
     for(u32 x=0;x<n->rlen;x+=28) {
      const u8 *p=n->ranges+x;
      if(be(p)==0x03000000 && be(p+4)==0 && be(p+8)==0x2c000000 && be(p+12)==0 && be(p+16)==0x2c000000 && be(p+20)==0 && be(p+24)==0x02000000) {
       matches++;candidate=(u8 *)p;
      }
     }
    }
   }
   depth--;
  } else if(tok==3) {
   u32 len,noff,at,bit=0;if(end-pos<8 || !depth)return -1;
   len=be(b+pos);noff=be(b+pos+4);pos+=8;if(len>end-pos || noff>=strsz)return -1;
   at=noff;while(at<strsz && b[stroff+at])at++;if(at==strsz)return -1;
   struct node *n=&nodes[depth-1];const u8 *name=b+stroff+noff;u32 namesz=at-noff+1;
   if(eq(name,namesz,"compatible")) {
    bit=1;
    for(u32 x=0;x<len;) {u32 y=x;while(y<len && b[pos+y])y++;if(y==len)return -1;
     if(eq(b+pos+x,y-x+1,"pci-host-cam-generic"))n->compat|=1;
     if(eq(b+pos+x,y-x+1,"pci-host-ecam-generic"))n->compat|=2;
     x=y+1;
    }
   } else if(eq(name,namesz,"#address-cells")){bit=2;if(len!=4)return -1;n->ac=be(b+pos);}
   else if(eq(name,namesz,"#size-cells")){bit=4;if(len!=4)return -1;n->sc=be(b+pos);}
   else if(eq(name,namesz,"ranges")){bit=8;n->ranges=b+pos;n->rlen=len;}
   else if(eq(name,namesz,"reg")){bit=16;n->reg=b+pos;n->reglen=len;}
   else if(eq(name,namesz,"bus-range")){bit=32;n->bus=b+pos;n->buslen=len;}
   if(n->seen&bit)return -1;
   n->seen|=bit;
   if(pos+len>0xfffffffcU)return -1;
   pos=(pos+len+3)&~3U;if(pos>end)return -1;
  } else if(tok==4)continue;
  else if(tok==9) {
   if(depth)return -1;
   str("UAVF_FDT_PCI_SUMMARY hosts=");hex(hosts);str(" matches=");hex(matches);str("\r\n");
   if(hosts==1 && matches==1){candidate[0]=2;return 1;}return 0;
  } else return -1;
 }
 return -1;
}
