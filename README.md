# 🎧 LisBook - A Simple Audio Book Player

<div align="center">

![Purple Abstract A Letter Free Logo](https://github.com/user-attachments/assets/3d283391-9e0c-4e34-b302-eb96ea4d159c)

[![GitHub stars](https://img.shields.io/github/stars/Ctoic/Lisbook?style=for-the-badge&color=yellow)](https://github.com/Ctoic/Lisbook/stargazers)
[![GitHub forks](https://img.shields.io/github/forks/Ctoic/Lisbook?style=for-the-badge&color=blue)](https://github.com/Ctoic/Lisbook/network)
[![GitHub issues](https://img.shields.io/github/issues/Ctoic/Lisbook?style=for-the-badge&color=red)](https://github.com/Ctoic/Lisbook/issues)
[![GitHub license](https://img.shields.io/github/license/Ctoic/Lisbook?style=for-the-badge&color=green)](https://github.com/Ctoic/Lisbook/blob/main/LICENSE)

*Immerse yourself in the world of audiobooks with simplicity and elegance* ✨

</div>

---

## 📖 Description

LisBook is a **beautifully crafted audiobook player** designed for book lovers who value simplicity and functionality. Transform your reading experience by listening to your favorite books in MP3 format with our intuitive and feature-rich player.

> 🌟 **"Reading is dreaming with open eyes"** - LisBook makes that dream even more accessible!

### ✨ Key Features:

<table>
<tr>
<td width="50%">

🎮 **Playback Controls**
- ▶️ **Play/Pause**: Seamless audio control
- ⏹️ **Stop**: Reset and restart anytime
- ⏭️ **Chapter Navigation**: Skip between chapters effortlessly

</td>
<td width="50%">

⚙️ **Customization**
- 🚀 **Speed Control**: Listen at your perfect pace
- 🔊 **Volume Adjustment**: Perfect audio levels
- 🎨 **Theme Options**: Personalize your experience

</td>
</tr>
</table>

LisBook is all about **simplicity and convenience**, making your audiobook journey smooth, customizable, and absolutely delightful! 🌈

---

## 📱 Screenshots

<div align="center">

![LisBook Screenshot](/Images/Lisbook-App-ScreeShot.jpg)

*Experience the clean and intuitive interface of LisBook*

</div>

---

## 🎃 Hacktoberfest Contribution Guide

<div align="center">

### 🎉 **Join the LisBook Community!** 🎉
*We're excited to be part of Hacktoberfest and would love your contributions!*

</div>

### 🚀 Ways to Contribute:

| 🐛 **Bug Fixes** | 🎨 **UI Improvements** | ✨ **New Features** | 📱 **Mobile Responsive** | 📚 **Documentation** |
|---|---|---|---|---|
| Spot and squash bugs | Enhance design & UX | Implement cool features | Improve device compatibility | Clarify and improve docs |

### 🔧 Quick Start Guide:

```bash
# 1. Fork this repository (click the Fork button above! ⭐)

# 2. Clone your fork
git clone https://github.com/YOUR_USERNAME/Lisbook.git
cd Lisbook

# 3. Create a new branch
git checkout -b feature/your-amazing-feature

# 4. Make your changes
# ... code, code, code ... 💻

# 5. Commit and push
git add .
git commit -m "✨ Add amazing feature"
git push origin feature/your-amazing-feature

# 6. Open a Pull Request
# Go to the original repo and click "New Pull Request" 🚀
```

### 🎯 Hacktoberfest Tips:

- ✅ Follow the [Hacktoberfest Guidelines](https://hacktoberfest.com/participation)
- 🤝 Be respectful and patient during reviews
- 💡 Check existing issues for contribution ideas
- 🎨 Feel free to suggest improvements!

<div align="center">

### 🏅 **Hall of Fame** 🏅

[![Contributors](https://contrib.rocks/image?repo=Ctoic/Lisbook)](https://github.com/Ctoic/Lisbook/graphs/contributors)

*Each contributor has made LisBook more amazing! Thank you for being part of our journey.* 💜

**Want to join this amazing community?** [Start contributing today!](#-hacktoberfest-contribution-guide) 🚀

</div>

---

## 📄 License

This project is licensed under the **MIT License** - see the [LICENSE](LICENSE) file for details.

---

## 👨‍💻 Author Info

<div align="center">

**Created with ❤️ by Najam Ali Abbas**

[![Twitter](https://img.shields.io/badge/Twitter-%40Ct0ic-1DA1F2?style=for-the-badge&logo=twitter&logoColor=white)](https://twitter.com/Ct0ic)
[![GitHub](https://img.shields.io/badge/GitHub-ctoic-181717?style=for-the-badge&logo=github&logoColor=white)](https://github.com/ctoic)
[![LinkedIn](https://img.shields.io/badge/LinkedIn-Ct0ic-0077B5?style=for-the-badge&logo=linkedin&logoColor=white)](https://www.linkedin.com/in/ct0ic/)

*Let's connect and build amazing things together!* 🤝

</div>

---

<div align="center">

### 🎯 **Ready to start your audiobook journey?** 

**[⭐ Star this repository](https://github.com/Ctoic/Lisbook)** • **[🍴 Fork and contribute](https://github.com/Ctoic/Lisbook/fork)** • **[📖 Try LisBook now!](#-lisbook---a-simple-audio-book-player)**

*Made with 💜 for the love of books and technology*

</div>


## Phase 1 — Security and catalogue integrity

This branch is a safety baseline, not a feature-complete release. Run `python -m http.server 8000` and open `http://localhost:8000`. The catalogue is metadata-only; use `player.html` to listen to local files. The chatbot, scanner and authentication are disabled. See [MEDIA_RIGHTS.md](MEDIA_RIGHTS.md) and [SECURITY.md](SECURITY.md). Run `python3 scripts/audit.py` and `node --check player.js` for static checks.
