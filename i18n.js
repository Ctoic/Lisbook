"use strict";
(()=>{
  const catalogue=window.LisbookCatalogue, key="lisbook-app-language";
  const nativeShell=navigator.userAgent.includes("LisbookAndroid/");
  const normalize=choice=>choice==="en"?"en":"fr";
  // Keep French as the default until dynamic strings and native locale parity are complete.
  let locale="fr";
  try{if(!nativeShell)locale=normalize(localStorage.getItem(key));}catch{}
  if(nativeShell)locale=/\bLisbookLocale\/en\b/.test(navigator.userAgent)?"en":"fr";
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
  document.addEventListener("DOMContentLoaded",()=>apply());
})();
