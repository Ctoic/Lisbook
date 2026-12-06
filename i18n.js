"use strict";
(()=>{
  const catalogue=window.LisbookCatalogue, key="lisbook-app-language";
  const nativeShell=navigator.userAgent.includes("LisbookAndroid/");
  const normalize=choice=>["fr","en"].includes(choice)?choice:"system";
  const resolve=(mode,system)=>mode==="system"?(String(system).toLowerCase().split("-")[0]==="fr"?"fr":"en"):mode;
  let mode="system";
  try{if(!nativeShell)mode=normalize(localStorage.getItem(key));}catch{}
  let locale=nativeShell?(/\bLisbookLocale\/en\b/.test(navigator.userAgent)?"en":"fr"):resolve(mode,navigator.language);
  function t(id,params={}){
    const value=catalogue[locale][id]??catalogue.fr[id]??id;
    return value.replace(/\{([a-z][a-z0-9_]*)\}/g,(match,name)=>Object.hasOwn(params,name)?String(params[name]):match);
  }
  function apply(root=document){
    const walker=document.createTreeWalker(root,NodeFilter.SHOW_COMMENT);
    let marker;
    while((marker=walker.nextNode())){
      if(!marker.data.startsWith("i18n:"))continue;
      const id=marker.data.slice(5),next=marker.nextSibling;
      if(next?.nodeType!==Node.TEXT_NODE||!Object.hasOwn(catalogue.fr,id))continue;
      const whitespace=next.data.match(/^(\s*)([\s\S]*?)(\s*)$/);
      next.data=whitespace[1]+t(id)+whitespace[3];
    }
    for(const el of root.querySelectorAll("[data-i18n-text],[data-i18n-aria-label],[data-i18n-title],[data-i18n-placeholder]")){
      if(el.dataset.i18nText)el.textContent=t(el.dataset.i18nText);
      for(const attr of ["aria-label","title","placeholder"]){
        const id=el.getAttribute("data-i18n-"+attr);if(id)el.setAttribute(attr,t(id));
      }
    }
    for(const template of root.querySelectorAll("template"))apply(template.content);
  }
  document.documentElement.lang=locale;
  window.LisbookI18n=Object.freeze({t,locale:()=>locale});
  document.addEventListener("DOMContentLoaded",()=>{
    apply();
    const picker=document.getElementById("app-language");
    if(!picker)return;
    if(nativeShell){picker.disabled=true;return;}
    picker.value=mode;
    picker.addEventListener("change",()=>{
      const next=normalize(picker.value);
      if(next===mode)return;
      try{localStorage.setItem(key,next);}catch{
        picker.value=mode;document.getElementById("language-status").textContent=t("settings.save_error");return;
      }
      // Only reload Settings. Never reload other tabs with open media or unsaved documents.
      location.reload();
    });
  });
})();
